package dev.crisscott.facturas.api;

import dev.crisscott.facturas.acceso.Cliente;
import dev.crisscott.facturas.factura.FacturasServicio;
import java.io.IOException;
import java.util.List;
import java.util.UUID;
import java.util.stream.IntStream;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.multipart.MultipartFile;
import org.springframework.web.server.ResponseStatusException;

/** Contrato en {@code specs/002-recibir-facturas/contracts/api.md}. */
@RestController
class LotesController {

  static final int MAXIMO_FACTURAS = 100;

  private final FacturasServicio facturas;

  LotesController(FacturasServicio facturas) {
    this.facturas = facturas;
  }

  record Lote(List<Recibida> facturas) {}

  record Recibida(String archivo, UUID folio) {}

  /** El tamaño de cada archivo lo limita {@code spring.servlet.multipart.max-file-size}. */
  @PostMapping(path = "/lotes", consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
  @ResponseStatus(HttpStatus.ACCEPTED)
  Lote recibir(
      @AuthenticationPrincipal Cliente cliente,
      @RequestParam("facturas") List<MultipartFile> archivos)
      throws IOException {
    if (archivos.size() > MAXIMO_FACTURAS) {
      throw new ResponseStatusException(
          HttpStatus.BAD_REQUEST, "Un lote lleva como máximo " + MAXIMO_FACTURAS + " facturas.");
    }
    for (int i = 0; i < archivos.size(); i++) {
      if (archivos.get(i).isEmpty()) {
        throw new ResponseStatusException(
            HttpStatus.BAD_REQUEST, "El archivo " + (i + 1) + " del lote está vacío.");
      }
    }
    List<UUID> folios = facturas.recibirLote(cliente.id(), archivos);
    return new Lote(
        IntStream.range(0, folios.size())
            .mapToObj(i -> new Recibida(archivos.get(i).getOriginalFilename(), folios.get(i)))
            .toList());
  }
}
