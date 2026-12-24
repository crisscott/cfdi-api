package dev.crisscott.facturas.mensajeria;

import static org.assertj.core.api.Assertions.assertThat;
import static org.awaitility.Awaitility.await;

import dev.crisscott.facturas.ClienteDePrueba;
import dev.crisscott.facturas.Contenedores;
import dev.crisscott.facturas.ValidadorFalso;
import dev.crisscott.facturas.factura.EstadoFactura;
import dev.crisscott.facturas.factura.Factura;
import dev.crisscott.facturas.factura.FacturasServicio;
import dev.crisscott.facturas.factura.ValidacionServicio;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Duration;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.CyclicBarrier;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;
import java.util.stream.IntStream;
import org.apache.kafka.clients.consumer.ConsumerRecord;
import org.apache.kafka.common.TopicPartition;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.annotation.Import;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.kafka.config.KafkaListenerEndpointRegistry;
import org.springframework.kafka.core.ConsumerFactory;
import org.springframework.kafka.core.KafkaTemplate;
import org.springframework.kafka.listener.ConcurrentMessageListenerContainer;
import org.springframework.kafka.listener.MessageListenerContainer;
import org.springframework.kafka.support.KafkaHeaders;
import org.testcontainers.DockerClientFactory;
import org.testcontainers.kafka.KafkaContainer;

/** Lo que Kafka promete y lo que no, con PostgreSQL y Kafka reales y un validador falso. */
@SpringBootTest(
    properties = {
      "avisos.intervalo=50ms",
      "avisos.espera-reintento=200ms",
      "spring.kafka.producer.properties.max.block.ms=1000",
      "spring.kafka.producer.properties.request.timeout.ms=1000",
      "spring.kafka.producer.properties.delivery.timeout.ms=2000"
    })
@Import({Contenedores.class, ClienteDePrueba.class, ValidadorFalso.class})
class MensajeriaTest {

  private static final Duration ESPERA = Duration.ofSeconds(60);

  @Autowired private FacturasServicio facturas;
  @Autowired private ValidacionServicio validacion;
  @Autowired private ValidadorFalso validador;
  @Autowired private JdbcClient jdbc;
  @Autowired private KafkaTemplate<String, String> kafka;
  @Autowired private ConsumerFactory<String, String> consumidores;
  @Autowired private KafkaListenerEndpointRegistry lectores;
  @Autowired private KafkaContainer servidorKafka;

  @BeforeEach
  void vaciar() {
    jdbc.sql("truncate facturas, hallazgos, avisos_pendientes").update();
    validador.reiniciar();
    esperarReparto();
  }

  @Test
  void cienFacturasDanCienResultadosSinRepetidos() {
    List<UUID> folios = enviar(100, "<invalida/>");

    esperarResultados(folios);

    assertThat(validador.validaciones).hasValue(100);
    assertThat(contar("select count(*) from facturas where estado = 'INVALIDA'")).isEqualTo(100);
    assertThat(contar("select count(*) from hallazgos")).isEqualTo(200);
    assertThat(contar("select count(*) from avisos_pendientes")).isZero();
    assertThat(contar("select count(*) from facturas where xml is not null")).isZero();
  }

  @Test
  void elAvisoLlevaSoloElFolio() {
    try (var consumidor = consumidores.createConsumer("prueba", "")) {
      consumidor.subscribe(List.of(KafkaConfig.TEMA));
      UUID folio = enviar(1, "<invalida/>").getFirst();

      List<String> avisos = new ArrayList<>();
      await()
          .atMost(ESPERA)
          .untilAsserted(
              () -> {
                consumidor
                    .poll(Duration.ofMillis(200))
                    .forEach(aviso -> avisos.add(aviso.key() + " " + aviso.value()));
                assertThat(avisos).contains(folio + " " + folio);
              });
    }
  }

  @Test
  void mientrasEsperaEstaRecibidaYSinHallazgos() {
    conLosLectoresDetenidos(
        () -> {
          UUID folio = enviar(1, "<invalida/>").getFirst();
          await().atMost(ESPERA).until(() -> contar("select count(*) from avisos_pendientes") == 0);

          Factura factura = factura(folio);
          assertThat(factura.estado()).isEqualTo(EstadoFactura.RECIBIDA);
          assertThat(factura.hallazgos()).isEmpty();
        });
  }

  @Test
  void siElLectorSeDetieneLasFacturasEsperanYSeValidanCuandoVuelve() {
    List<UUID> folios = conLosLectoresDetenidos(() -> enviar(20, "<valida/>"));

    esperarResultados(folios);
    assertThat(validador.validaciones).hasValue(20);
  }

  @Test
  void siKafkaSeCaeSeSiguenRecibiendoFacturasYSeValidanCuandoVuelve() {
    var docker = DockerClientFactory.instance().client();
    List<UUID> folios;
    docker.pauseContainerCmd(servidorKafka.getContainerId()).exec();
    try {
      folios = enviar(5, "<valida/>");
      // Más que delivery.timeout.ms: al menos un intento de publicar ya falló.
      await()
          .during(Duration.ofSeconds(4))
          .atMost(Duration.ofSeconds(10))
          .until(() -> contar("select count(*) from avisos_pendientes") == 5);
    } finally {
      docker.unpauseContainerCmd(servidorKafka.getContainerId()).exec();
    }

    esperarResultados(folios);
  }

  @Test
  void unaFallaQueSeResuelveEnElTercerReintentoNoDejaRastro() {
    validador.fallas.set(3);
    UUID folio = enviar(1, "<valida/>").getFirst();

    esperarResultados(List.of(folio));

    assertThat(factura(folio).estado()).isEqualTo(EstadoFactura.VALIDA);
    assertThat(validador.validaciones).hasValue(4);
  }

  @Test
  void unaFacturaQueFallaSiempreSeApartaYLasDemasSiguen() {
    UUID mala = enviar(1, "<imposible/>").getFirst();
    // Suficientes para que varias caigan detrás de ella, en su misma partición.
    List<UUID> buenas = enviar(30, "<valida/>");

    esperarResultados(buenas);
    esperarResultados(List.of(mala));

    assertThat(factura(mala).estado()).isEqualTo(EstadoFactura.ERROR);
    assertThat(contar("select count(*) from facturas where estado = 'VALIDA'")).isEqualTo(30);
    // La primera vez y tres reintentos.
    assertThat(validador.validaciones).hasValue(34);
  }

  @Test
  void laColaDeErroresLlevaElFolioYElTipoDeFallaPeroNingunDato() {
    UUID folio = enviar(1, "<imposible/>").getFirst();

    var aviso = esperarEnColaDeErrores(folio.toString());

    assertThat(aviso.key()).isEqualTo(folio.toString());
    Map<String, String> encabezados = new HashMap<>();
    aviso
        .headers()
        .forEach(h -> encabezados.put(h.key(), new String(h.value(), StandardCharsets.UTF_8)));
    assertThat(encabezados)
        .containsKey(KafkaHeaders.DLT_EXCEPTION_FQCN)
        .doesNotContainKeys(
            KafkaHeaders.DLT_EXCEPTION_MESSAGE, KafkaHeaders.DLT_EXCEPTION_STACKTRACE);
    assertThat(encabezados.values()).noneMatch(v -> v.contains("RFC-SECRETO"));
  }

  @Test
  void unAvisoSinFolioSeApartaSinDetenerALosDemas() {
    String basura = "no es un folio " + UUID.randomUUID();
    kafka.send(KafkaConfig.TEMA, 0, "x", basura);
    List<UUID> folios = enviar(10, "<valida/>");

    assertThat(esperarEnColaDeErrores(basura).value()).isEqualTo(basura);
    esperarResultados(folios);
  }

  @Test
  void unaFacturaEnErrorSeValidaAlReintentarla() throws Exception {
    validador.fallas.set(4);
    UUID folio = enviar(1, "<invalida/>").getFirst();
    esperarResultados(List.of(folio));
    assertThat(factura(folio).estado()).isEqualTo(EstadoFactura.ERROR);

    jdbc.sql(Files.readString(Path.of("scripts/reintentar-errores.sql"))).update();
    esperarResultados(List.of(folio));

    assertThat(factura(folio).estado()).isEqualTo(EstadoFactura.INVALIDA);
    assertThat(contar("select count(*) from facturas where xml is not null")).isZero();
  }

  @Test
  void unAvisoRepetidoSeIgnora() throws Exception {
    UUID folio = enviar(1, "<invalida/>").getFirst();
    esperarResultados(List.of(folio));

    var repetido =
        kafka.send(KafkaConfig.TEMA, folio.toString(), folio.toString()).get(10, TimeUnit.SECONDS);
    esperarLectura(
        new TopicPartition(KafkaConfig.TEMA, repetido.getRecordMetadata().partition()),
        repetido.getRecordMetadata().offset());

    assertThat(validador.validaciones).hasValue(1);
    assertThat(factura(folio).hallazgos()).hasSize(2);
  }

  @Test
  void dosAvisosIgualesALaVezGuardanUnSoloResultado() {
    UUID folio =
        conLosLectoresDetenidos(
            () -> {
              UUID enviada = enviar(1, "<invalida/>").getFirst();
              CyclicBarrier ambosValidando = new CyclicBarrier(2);
              validador.durante = () -> esperar(ambosValidando);

              // Con hilos propios: el grupo común de Java puede tener uno solo si hay pocos núcleos.
              try (var hilos = Executors.newVirtualThreadPerTaskExecutor()) {
                CompletableFuture.allOf(
                        CompletableFuture.runAsync(() -> validacion.validar(enviada), hilos),
                        CompletableFuture.runAsync(() -> validacion.validar(enviada), hilos))
                    .join();
              }

              assertThat(validador.validaciones).hasValue(2);
              validador.reiniciar();
              return enviada;
            });

    assertThat(factura(folio).hallazgos())
        .containsExactly(ValidadorFalso.ERROR, ValidadorFalso.AVISO);
  }

  @Test
  void elAvisoDeUnaFacturaQueNoExisteSeIgnora() {
    validacion.validar(UUID.randomUUID());

    assertThat(validador.validaciones).hasValue(0);
  }

  private List<UUID> enviar(int cuantas, String xml) {
    return IntStream.range(0, cuantas)
        .mapToObj(i -> facturas.recibir(ClienteDePrueba.ID, xml.getBytes(StandardCharsets.UTF_8)))
        .toList();
  }

  private Factura factura(UUID folio) {
    return facturas.buscar(ClienteDePrueba.ID, folio).orElseThrow();
  }

  private void esperarResultados(List<UUID> folios) {
    await()
        .atMost(ESPERA)
        .untilAsserted(
            () ->
                assertThat(folios)
                    .allSatisfy(
                        folio ->
                            assertThat(factura(folio).estado())
                                .isNotEqualTo(EstadoFactura.RECIBIDA)));
  }

  private ConsumerRecord<String, String> esperarEnColaDeErrores(String contenido) {
    try (var consumidor = consumidores.createConsumer("prueba-" + UUID.randomUUID(), "")) {
      consumidor.subscribe(List.of(KafkaConfig.TEMA_ERRORES));
      List<ConsumerRecord<String, String>> avisos = new ArrayList<>();
      await()
          .atMost(ESPERA)
          .untilAsserted(
              () -> {
                consumidor.poll(Duration.ofMillis(200)).forEach(avisos::add);
                assertThat(avisos).anyMatch(aviso -> contenido.equals(aviso.value()));
              });
      return avisos.stream().filter(a -> contenido.equals(a.value())).findFirst().orElseThrow();
    }
  }

  /**
   * Espera a que cada lector tenga su partición. Si una cambia de lector a medio reintento, el nuevo
   * empieza la cuenta desde cero y sobran validaciones.
   */
  private void esperarReparto() {
    var lector =
        (ConcurrentMessageListenerContainer<?, ?>)
            lectores.getListenerContainer("lector-avisos");
    await()
        .atMost(ESPERA)
        .untilAsserted(
            () ->
                assertThat(lector.getContainers())
                    .hasSize(3)
                    .allSatisfy(c -> assertThat(c.getAssignedPartitions()).hasSize(1)));
  }

  /** Espera a que el grupo dé por leído el aviso que está en {@code offset}. */
  private void esperarLectura(TopicPartition particion, long offset) {
    try (var consumidor = consumidores.createConsumer("validador", "consulta")) {
      await()
          .atMost(ESPERA)
          .until(
              () -> {
                var leido = consumidor.committed(Set.of(particion)).get(particion);
                return leido != null && leido.offset() > offset;
              });
    }
  }

  private interface Accion<T> {
    T correr();
  }

  private void conLosLectoresDetenidos(Runnable accion) {
    conLosLectoresDetenidos(
        () -> {
          accion.run();
          return null;
        });
  }

  private <T> T conLosLectoresDetenidos(Accion<T> accion) {
    MessageListenerContainer lector = lectores.getListenerContainer("lector-avisos");
    CountDownLatch detenido = new CountDownLatch(1);
    lector.stop(detenido::countDown);
    try {
      assertThat(detenido.await(30, TimeUnit.SECONDS)).isTrue();
      return accion.correr();
    } catch (InterruptedException e) {
      throw new IllegalStateException(e);
    } finally {
      lector.start();
    }
  }

  private static void esperar(CyclicBarrier barrera) {
    try {
      barrera.await(20, TimeUnit.SECONDS);
    } catch (Exception e) {
      throw new IllegalStateException(e);
    }
  }

  private long contar(String sql) {
    return jdbc.sql(sql).query(Long.class).single();
  }
}
