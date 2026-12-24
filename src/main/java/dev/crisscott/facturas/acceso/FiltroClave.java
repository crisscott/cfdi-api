package dev.crisscott.facturas.acceso;

import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import java.io.IOException;
import java.util.List;
import java.util.Optional;
import org.springframework.dao.DataAccessException;
import org.springframework.http.HttpHeaders;
import org.springframework.security.core.context.SecurityContext;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.web.authentication.preauth.PreAuthenticatedAuthenticationToken;
import org.springframework.web.filter.OncePerRequestFilter;
import org.springframework.web.servlet.HandlerExceptionResolver;

/**
 * Identifica al cliente por la clave de {@code Authorization: Bearer}.
 *
 * <p>Sin una clave válida deja pasar la petición sin cliente, y {@link SeguridadConfig} decide si la
 * ruta lo necesita.
 */
class FiltroClave extends OncePerRequestFilter {

  private static final String ESQUEMA = "Bearer ";

  private final ClientesRepositorio clientes;
  private final HandlerExceptionResolver errores;

  FiltroClave(ClientesRepositorio clientes, HandlerExceptionResolver errores) {
    this.clientes = clientes;
    this.errores = errores;
  }

  @Override
  protected void doFilterInternal(
      HttpServletRequest peticion, HttpServletResponse respuesta, FilterChain cadena)
      throws ServletException, IOException {
    Optional<Cliente> cliente;
    try {
      cliente = clave(peticion).flatMap(clientes::buscarPorClave);
    } catch (DataAccessException e) {
      // Un filtro corre antes que los controladores: sin esto, el error saldría con otro formato.
      errores.resolveException(peticion, respuesta, null, e);
      return;
    }
    cliente.ifPresent(
        c -> {
          SecurityContext contexto = SecurityContextHolder.createEmptyContext();
          contexto.setAuthentication(new PreAuthenticatedAuthenticationToken(c, null, List.of()));
          SecurityContextHolder.setContext(contexto);
        });
    cadena.doFilter(peticion, respuesta);
  }

  private static Optional<String> clave(HttpServletRequest peticion) {
    // El nombre del esquema no distingue mayúsculas (RFC 9110).
    return Optional.ofNullable(peticion.getHeader(HttpHeaders.AUTHORIZATION))
        .filter(valor -> valor.regionMatches(true, 0, ESQUEMA, 0, ESQUEMA.length()))
        .map(valor -> valor.substring(ESQUEMA.length()).strip());
  }
}
