package dev.crisscott.facturas;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import dev.crisscott.facturas.validacion.ValidadorFactura;
import java.io.IOException;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.testcontainers.service.connection.ServiceConnection;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.core.io.ClassPathResource;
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
  void elValidadorFuncionaDentroDeSpringBoot() throws IOException {
    byte[] xml =
        new ClassPathResource("dev/crisscott/cfdi/fixtures/cfdi/valid/ingreso.xml")
            .getContentAsByteArray();

    assertThat(validador.validar(xml).esValida()).isTrue();
  }
}
