package dev.crisscott.facturas;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;

import java.util.UUID;
import org.springframework.boot.ApplicationRunner;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.boot.webmvc.test.autoconfigure.MockMvcBuilderCustomizer;
import org.springframework.context.annotation.Bean;
import org.springframework.http.HttpHeaders;
import org.springframework.jdbc.core.simple.JdbcClient;

/** Un cliente con clave, que MockMvc manda en todas las peticiones. */
@TestConfiguration
public class ClienteDePrueba {

  public static final UUID ID = UUID.fromString("00000000-0000-0000-0000-000000000001");
  public static final String CLAVE = "clave-de-prueba";

  /** Crea un cliente con una clave. */
  public static void crear(JdbcClient jdbc, UUID id, String clave) {
    jdbc.sql("insert into clientes (id, nombre) values (?, ?) on conflict do nothing")
        .params(id, id.toString())
        .update();
    jdbc.sql(
            """
            insert into claves (cliente_id, hash) values (?, sha256(convert_to(?, 'UTF8')))
            on conflict do nothing
            """)
        .params(id, clave)
        .update();
  }

  @Bean
  ApplicationRunner crearCliente(JdbcClient jdbc) {
    return args -> crear(jdbc, ID, CLAVE);
  }

  @Bean
  MockMvcBuilderCustomizer mandarClave() {
    return mvc ->
        mvc.defaultRequest(get("/").header(HttpHeaders.AUTHORIZATION, "Bearer " + CLAVE));
  }
}
