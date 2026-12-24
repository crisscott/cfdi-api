package dev.crisscott.facturas;

import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.boot.security.autoconfigure.UserDetailsServiceAutoConfiguration;
import org.springframework.scheduling.annotation.EnableScheduling;

// Sin esto, Spring Boot crea un usuario y escribe su contraseña en los registros. Aquí no hay usuarios.
@SpringBootApplication(exclude = UserDetailsServiceAutoConfiguration.class)
@EnableScheduling
public class CfdiApiApplication {

  public static void main(String[] args) {
    SpringApplication.run(CfdiApiApplication.class, args);
  }
}
