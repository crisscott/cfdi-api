package dev.crisscott.facturas.acceso;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.UUID;
import org.flywaydb.core.Flyway;
import org.junit.jupiter.api.Test;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.jdbc.datasource.DriverManagerDataSource;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;
import org.testcontainers.postgresql.PostgreSQLContainer;

/** La migración a clientes, sobre una base vacía y sobre una que ya tenía facturas. */
@Testcontainers
class MigracionClientesTest {

  @Container
  private static final PostgreSQLContainer POSTGRES = new PostgreSQLContainer("postgres:18");

  @Test
  void lasFacturasQueYaExistianQuedanANombreDeAnterior() {
    JdbcClient jdbc = base("con_facturas");
    migrar("con_facturas", "3");
    UUID folio = UUID.randomUUID();
    jdbc.sql("insert into facturas (folio, estado) values (?, 'INVALIDA')").param(folio).update();
    jdbc.sql(
            """
            insert into hallazgos (folio, orden, codigo, severidad, mensaje, referencia)
            values (?, 0, 'X-001', 'ERROR', 'm', 'r')
            """)
        .param(folio)
        .update();

    migrar("con_facturas", "4");

    assertThat(
            jdbc.sql("select nombre from facturas join clientes on id = cliente_id where folio = ?")
                .param(folio)
                .query(String.class)
                .single())
        .isEqualTo("anterior");
    assertThat(jdbc.sql("select count(*) from claves").query(Long.class).single()).isZero();
  }

  @Test
  void sinFacturasNoCreaNingunCliente() {
    JdbcClient jdbc = base("vacia");
    migrar("vacia", "4");

    assertThat(jdbc.sql("select count(*) from clientes").query(Long.class).single()).isZero();
  }

  private static void migrar(String esquema, String version) {
    Flyway.configure()
        .dataSource(POSTGRES.getJdbcUrl(), POSTGRES.getUsername(), POSTGRES.getPassword())
        .schemas(esquema)
        .target(version)
        .load()
        .migrate();
  }

  private static JdbcClient base(String esquema) {
    return JdbcClient.create(
        new DriverManagerDataSource(
            POSTGRES.getJdbcUrl() + "&currentSchema=" + esquema,
            POSTGRES.getUsername(),
            POSTGRES.getPassword()));
  }
}
