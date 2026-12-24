package dev.crisscott.facturas.api;

import dev.crisscott.facturas.acceso.Cliente;
import dev.crisscott.facturas.factura.EstadoFactura;
import dev.crisscott.facturas.factura.Factura;
import dev.crisscott.facturas.factura.FacturasServicio;
import dev.crisscott.facturas.factura.PaginaFacturas;
import java.io.IOException;
import java.io.InputStream;
import java.net.URI;
import java.util.UUID;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.server.ResponseStatusException;

/** Contrato en {@code specs/002-recibir-facturas/contracts/api.md}. */
@RestController
@RequestMapping("/facturas")
class FacturasController {

  static final int MAXIMO_BYTES = 2 * 1024 * 1024;
  static final int MAXIMO_POR_PAGINA = 100;

  private final FacturasServicio facturas;

  FacturasController(FacturasServicio facturas) {
    this.facturas = facturas;
  }

  record Recibida(UUID folio) {}

  /** Responde antes de validar: el resultado se consulta con el folio. */
  @PostMapping(consumes = {MediaType.APPLICATION_XML_VALUE, MediaType.TEXT_XML_VALUE})
  ResponseEntity<Recibida> recibir(
      @AuthenticationPrincipal Cliente cliente, InputStream cuerpo)
      throws IOException {
    // Un byte de más basta para saber que se pasó, aunque no llegue Content-Length.
    byte[] xml = cuerpo.readNBytes(MAXIMO_BYTES + 1);
    if (xml.length == 0) {
      throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "El envío está vacío.");
    }
    if (xml.length > MAXIMO_BYTES) {
      throw new ResponseStatusException(
          HttpStatus.CONTENT_TOO_LARGE, "La factura pasa del máximo de 2 MB.");
    }
    UUID folio = facturas.recibir(cliente.id(), xml);
    return ResponseEntity.accepted()
        .location(URI.create("/facturas/" + folio))
        .body(new Recibida(folio));
  }

  @GetMapping("/{folio}")
  Factura consultar(@AuthenticationPrincipal Cliente cliente, @PathVariable UUID folio) {
    return facturas
        .buscar(cliente.id(), folio)
        .orElseThrow(
            () ->
                new ResponseStatusException(
                    HttpStatus.NOT_FOUND, "No existe una factura con ese folio."));
  }

  @GetMapping
  PaginaFacturas listar(
      @AuthenticationPrincipal Cliente cliente,
      @RequestParam(required = false) EstadoFactura estado,
      @RequestParam(defaultValue = "0") int pagina,
      @RequestParam(defaultValue = "20") int tamano) {
    if (pagina < 0) {
      throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "La página empieza en 0.");
    }
    if (tamano < 1 || tamano > MAXIMO_POR_PAGINA) {
      throw new ResponseStatusException(
          HttpStatus.BAD_REQUEST, "El tamaño de página va de 1 a " + MAXIMO_POR_PAGINA + ".");
    }
    return facturas.listar(cliente.id(), estado, pagina, tamano);
  }
}
