
package com.tfg.ticketflow.config;

import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.http.HttpMethod;
import org.springframework.http.HttpStatus;
import org.springframework.security.authentication.AuthenticationManager;
import org.springframework.security.config.annotation.authentication.configuration.AuthenticationConfiguration;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.config.annotation.web.configurers.AbstractHttpConfigurer;
import org.springframework.security.config.http.SessionCreationPolicy;
import org.springframework.security.web.SecurityFilterChain;
import org.springframework.security.web.authentication.HttpStatusEntryPoint;

@Configuration
public class SecurityConfig {

        @Bean
        public SecurityFilterChain securityFilterChain(
                HttpSecurity http,
                JwtUsuarioAuthenticationConverter jwtConverter) throws Exception {

        http
                .authorizeHttpRequests(auth -> auth

                        // Recursos públicos del frontend
                        .requestMatchers(
                                "/", "/index.html", "/css/**",
                                "/js/**", "/favicon.ico", "/error"
                        ).permitAll()

                        // Swagger y documentación de la API
                        .requestMatchers(
                                "/swagger-ui/**",
                                "/swagger-ui.html",
                                "/v3/api-docs/**"
                        ).permitAll()

                        // Registro e inicio de sesión
                        .requestMatchers(
                                HttpMethod.POST,
                                "/api/v1/usuarios/registro",
                                "/api/v1/auth/login"
                        ).permitAll()

                        // Consulta pública de imágenes
                        .requestMatchers(
                                HttpMethod.GET,
                                "/api/v1/imagenes/eventos/*"
                        ).permitAll()

                        .requestMatchers(
                                HttpMethod.POST,
                                "/api/v1/usuarios/solicitudes-organizador"
                        ).hasRole("COMPRADOR")
                        .requestMatchers(
                                HttpMethod.GET,
                                "/api/v1/usuarios/solicitudes-organizador"
                        ).hasAnyRole("COMPRADOR", "ORGANIZADOR")
                        .requestMatchers(
                                HttpMethod.GET,
                                "/api/v1/admin/solicitudes-organizador"
                        ).hasRole("ADMIN")
                        .requestMatchers(
                                HttpMethod.PATCH,
                                "/api/v1/admin/solicitudes-organizador/*/aprobar",
                                "/api/v1/admin/solicitudes-organizador/*/rechazar"
                        ).hasRole("ADMIN")

                        // Cuentas validadoras del organizador
                        .requestMatchers(
                                HttpMethod.GET,
                                "/api/v1/organizador/validadores"
                        ).hasRole("ORGANIZADOR")
                        .requestMatchers(
                                HttpMethod.POST,
                                "/api/v1/organizador/validadores"
                        ).hasRole("ORGANIZADOR")
                        .requestMatchers(
                                HttpMethod.PATCH,
                                "/api/v1/organizador/validadores/*/desactivar"
                        ).hasRole("ORGANIZADOR")

                        // Consultas privadas de eventos
                        .requestMatchers(
                                HttpMethod.GET,
                                "/api/v1/eventos/mis-eventos",
                                "/api/v1/eventos/*/tipos-entrada/gestion"
                        ).hasRole("ORGANIZADOR")

                        // Consultas públicas de eventos y entradas
                        .requestMatchers(
                                HttpMethod.GET,
                                "/api/v1/eventos",
                                "/api/v1/eventos/*",
                                "/api/v1/eventos/*/tipos-entrada",
                                "/api/v1/eventos/*/tipos-entrada/*/disponibilidad"
                        ).permitAll()

                        // Crear eventos
                        .requestMatchers(
                                HttpMethod.POST,
                                "/api/v1/eventos"
                        ).hasRole("ORGANIZADOR")

                        // Subir imágenes de eventos
                        .requestMatchers(
                                HttpMethod.POST,
                                "/api/v1/eventos/*/imagen"
                        ).hasRole("ORGANIZADOR")

                        // Modificar eventos
                        .requestMatchers(
                                HttpMethod.PUT,
                                "/api/v1/eventos/*"
                        ).hasRole("ORGANIZADOR")

                        // Cambiar el estado de eventos
                        .requestMatchers(
                                HttpMethod.PATCH,
                                "/api/v1/eventos/*/publicar",
                                "/api/v1/eventos/*/cancelar",
                                "/api/v1/eventos/*/finalizar",
                                "/api/v1/eventos/*/retirar"
                        ).hasRole("ORGANIZADOR")

                        // Crear tipos de entrada
                        .requestMatchers(
                                HttpMethod.POST,
                                "/api/v1/eventos/*/tipos-entrada"
                        ).hasRole("ORGANIZADOR")

                        // Modificar tipos de entrada
                        .requestMatchers(
                                HttpMethod.PUT,
                                "/api/v1/eventos/*/tipos-entrada/*"
                        ).hasRole("ORGANIZADOR")

                        // Activar o desactivar tipos de entrada
                        .requestMatchers(
                                HttpMethod.PATCH,
                                "/api/v1/eventos/*/tipos-entrada/*/activo"
                        ).hasRole("ORGANIZADOR")

                        // Eliminar tipos de entrada
                        .requestMatchers(
                                HttpMethod.DELETE,
                                "/api/v1/eventos/*/tipos-entrada/*"
                        ).hasRole("ORGANIZADOR")

                        // Reservas: compradores y organizadores
                        .requestMatchers(
                                "/api/v1/reservas",
                                "/api/v1/reservas/**"
                        ).hasAnyRole("COMPRADOR", "ORGANIZADOR")

                        // Consultar y modificar el perfil propio
                        .requestMatchers(
                                HttpMethod.GET,
                                "/api/v1/usuarios/perfil"
                        ).authenticated()

                        .requestMatchers(
                                HttpMethod.PUT,
                                "/api/v1/usuarios/perfil",
                                "/api/v1/usuarios/perfil/password"
                        ).authenticated()

                        // Cualquier ruta no declarada queda denegada
                        .anyRequest().denyAll()
                )

                // Autenticación sin sesiones de servidor
                .formLogin(AbstractHttpConfigurer::disable)
                .httpBasic(AbstractHttpConfigurer::disable)
                .csrf(AbstractHttpConfigurer::disable)

                .sessionManagement(session -> session
                        .sessionCreationPolicy(SessionCreationPolicy.STATELESS)
                )

                // Responder 401 ante peticiones no autenticadas
                .exceptionHandling(ex -> ex
                        .authenticationEntryPoint(
                                new HttpStatusEntryPoint(HttpStatus.UNAUTHORIZED))
                )

                // Validación del JWT y de los permisos actuales
                .oauth2ResourceServer(oauth2 -> oauth2
                        .jwt(jwt -> jwt
                                .jwtAuthenticationConverter(jwtConverter))
                );

                return http.build();
        }

        @Bean
        public AuthenticationManager authenticationManager(
                AuthenticationConfiguration configuration) throws Exception {

                return configuration.getAuthenticationManager();
        }
}
