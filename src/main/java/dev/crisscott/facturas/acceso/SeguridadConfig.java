package dev.crisscott.facturas.acceso;

import jakarta.servlet.DispatcherType;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.config.annotation.web.configurers.AbstractHttpConfigurer;
import org.springframework.security.config.http.SessionCreationPolicy;
import org.springframework.security.web.AuthenticationEntryPoint;
import org.springframework.security.web.SecurityFilterChain;
import org.springframework.security.web.authentication.AnonymousAuthenticationFilter;
import org.springframework.web.server.ResponseStatusException;
import org.springframework.web.servlet.HandlerExceptionResolver;

/**
 * Toda ruta pide una clave, salvo la salud y las métricas, que están en otro puerto. Una ruta nueva
 * queda protegida sola.
 */
@Configuration(proxyBeanMethods = false)
class SeguridadConfig {

  @Bean
  SecurityFilterChain seguridad(
      HttpSecurity http,
      ClientesRepositorio clientes,
      @Qualifier("handlerExceptionResolver") HandlerExceptionResolver errores) {
    return http
        // CSRF protege a los navegadores que mandan cookies. Aquí no hay cookies ni sesiones.
        .csrf(AbstractHttpConfigurer::disable)
        .logout(AbstractHttpConfigurer::disable)
        .requestCache(AbstractHttpConfigurer::disable)
        .sessionManagement(s -> s.sessionCreationPolicy(SessionCreationPolicy.STATELESS))
        // FiltroClave no es un bean para que Spring Boot no lo agregue también fuera de esta cadena.
        .addFilterBefore(new FiltroClave(clientes, errores), AnonymousAuthenticationFilter.class)
        .authorizeHttpRequests(
            rutas ->
                rutas
                    // La página de error de una petición que ya pasó por aquí.
                    .dispatcherTypeMatchers(DispatcherType.ERROR)
                    .permitAll()
                    .requestMatchers("/actuator/health", "/actuator/prometheus")
                    .permitAll()
                    .anyRequest()
                    .authenticated())
        .exceptionHandling(e -> e.authenticationEntryPoint(sinClave(errores)))
        .build();
  }

  /** La misma respuesta si la clave falta, no existe o está revocada. */
  private static AuthenticationEntryPoint sinClave(HandlerExceptionResolver errores) {
    return (peticion, respuesta, e) -> {
      respuesta.setHeader(HttpHeaders.WWW_AUTHENTICATE, "Bearer");
      errores.resolveException(
          peticion,
          respuesta,
          null,
          new ResponseStatusException(
              HttpStatus.UNAUTHORIZED,
              "Falta una clave válida. Envíala como Authorization: Bearer CLAVE."));
    };
  }
}
