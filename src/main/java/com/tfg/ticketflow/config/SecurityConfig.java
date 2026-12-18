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
                // Actuator: solo endpoints de lectura expresamente habilitados en docker.
                // El puerto de gestion no se publica; Nginx bloquea estas rutas.
                .requestMatchers(HttpMethod.GET, "/actuator/health", "/actuator/health/readiness",
                        "/actuator/health/liveness", "/actuator/prometheus", "/readyz", "/livez").permitAll()

                // Frontend estático
                .requestMatchers(
                        "/", "/index.html", "/css/**", "/js/**",
                        "/favicon.ico", "/error"
                ).permitAll()

                // Documentación
                .requestMatchers(
                        "/swagger-ui/**", "/swagger-ui.html", "/v3/api-docs/**"
                ).permitAll()

                // Registro y login
                .requestMatchers(
                        HttpMethod.POST,
                        "/api/v1/usuarios/registro", "/api/v1/auth/login",
                        "/api/v1/usuarios/verificacion-email/solicitar",
                        "/api/v1/usuarios/verificacion-email/confirmar"
                ).permitAll()

                // Activación sin JWT: el código aleatorio actúa como credencial.
                .requestMatchers(
                        HttpMethod.POST, "/api/v1/validadores/activar"
                ).permitAll()

                // Imágenes públicas
                .requestMatchers(
                        HttpMethod.GET, "/api/v1/imagenes/eventos/*"
                ).permitAll()

                // Solicitud para convertirse en organizador
                .requestMatchers(
                        HttpMethod.POST, "/api/v1/usuarios/solicitudes-organizador"
                ).hasRole("COMPRADOR")

                // Consulta propia: comprador o usuario ya aprobado
                .requestMatchers(
                        HttpMethod.GET, "/api/v1/usuarios/solicitudes-organizador"
                ).hasAnyRole("COMPRADOR", "ORGANIZADOR")

                // Estadísticas de negocio: acceso exclusivo del administrador.
                .requestMatchers(HttpMethod.GET, "/api/v1/admin/estadisticas",
                        "/api/v1/admin/estadisticas/opciones").hasRole("ADMIN")

                // Gestión administrativa de solicitudes
                .requestMatchers(
                        HttpMethod.GET,
                        "/api/v1/admin/solicitudes-organizador",
                        "/api/v1/admin/solicitudes-organizador/historial/*"
                ).hasRole("ADMIN")

                .requestMatchers(
                        HttpMethod.PATCH,
                        "/api/v1/admin/solicitudes-organizador/*/aprobar",
                        "/api/v1/admin/solicitudes-organizador/*/rechazar"
                ).hasRole("ADMIN")

                // Cuentas de empleados: exclusivamente el organizador.
                .requestMatchers(
                        HttpMethod.GET, "/api/v1/organizador/validadores"
                ).hasRole("ORGANIZADOR")
                .requestMatchers(
                        HttpMethod.POST,
                        "/api/v1/organizador/validadores",
                        "/api/v1/organizador/validadores/*/regenerar-codigo",
                        "/api/v1/organizador/validadores/*/recuperar"
                ).hasRole("ORGANIZADOR")
                .requestMatchers(
                        HttpMethod.PATCH,
                        "/api/v1/organizador/validadores/*/desactivar",
                        "/api/v1/organizador/validadores/*/suspender",
                        "/api/v1/organizador/validadores/*/reactivar",
                        "/api/v1/organizador/validadores/*/archivar"
                ).hasRole("ORGANIZADOR")

                .requestMatchers(HttpMethod.GET, "/api/v1/validador/eventos").hasRole("VALIDADOR")
                .requestMatchers(HttpMethod.POST, "/api/v1/validador/eventos/*/validar",
                        "/api/v1/validador/eventos/*/escanear").hasRole("VALIDADOR")
                .requestMatchers(HttpMethod.GET, "/api/v1/eventos/*/validadores").hasRole("ORGANIZADOR")
                .requestMatchers(HttpMethod.PUT, "/api/v1/eventos/*/validadores/*").hasRole("ORGANIZADOR")
                .requestMatchers(HttpMethod.DELETE, "/api/v1/eventos/*/validadores/*").hasRole("ORGANIZADOR")

                // Gestión privada de eventos
                .requestMatchers(
                        HttpMethod.GET,
                        "/api/v1/eventos/mis-eventos",
                        "/api/v1/eventos/*/tipos-entrada/gestion"
                ).hasRole("ORGANIZADOR")

                // Catálogo público
                .requestMatchers(
                        HttpMethod.GET,
                        "/api/v1/eventos",
                        "/api/v1/eventos/*",
                        "/api/v1/eventos/*/tipos-entrada",
                        "/api/v1/eventos/*/tipos-entrada/*/disponibilidad"
                ).permitAll()

                // Crear eventos
                .requestMatchers(
                        HttpMethod.POST, "/api/v1/eventos"
                ).hasRole("ORGANIZADOR")

                // Imágenes del organizador
                .requestMatchers(
                        HttpMethod.POST, "/api/v1/eventos/*/imagen"
                ).hasRole("ORGANIZADOR")

                // Editar eventos
                .requestMatchers(
                        HttpMethod.PUT, "/api/v1/eventos/*"
                ).hasRole("ORGANIZADOR")

                // Transiciones de estado de eventos
                .requestMatchers(
                        HttpMethod.PATCH,
                        "/api/v1/eventos/*/publicar",
                        "/api/v1/eventos/*/cancelar",
                        "/api/v1/eventos/*/finalizar",
                        "/api/v1/eventos/*/retirar"
                ).hasRole("ORGANIZADOR")

                // Crear tipos de entrada
                .requestMatchers(
                        HttpMethod.POST, "/api/v1/eventos/*/tipos-entrada"
                ).hasRole("ORGANIZADOR")

                // Modificar tipos de entrada
                .requestMatchers(
                        HttpMethod.PUT, "/api/v1/eventos/*/tipos-entrada/*"
                ).hasRole("ORGANIZADOR")

                // Activar/desactivar tipos de entrada
                .requestMatchers(
                        HttpMethod.PATCH,
                        "/api/v1/eventos/*/tipos-entrada/*/activo"
                ).hasRole("ORGANIZADOR")

                // Eliminar tipos de entrada
                .requestMatchers(
                        HttpMethod.DELETE, "/api/v1/eventos/*/tipos-entrada/*"
                ).hasRole("ORGANIZADOR")

                // Reservar y administrar reservas propias
                .requestMatchers(
                        "/api/v1/reservas", "/api/v1/reservas/**"
                ).hasAnyRole("COMPRADOR", "ORGANIZADOR")

                .requestMatchers(HttpMethod.GET, "/api/v1/eventos/*/reventas", "/api/v1/eventos/*/reventas/tipos").permitAll()
                .requestMatchers("/api/v1/entradas/*/transferir", "/api/v1/entradas/*/reventa",
                        "/api/v1/eventos/*/reventas/comprar", "/api/v1/reventas/mias",
                        "/api/v1/entradas/*/historial", "/api/v1/entradas/notificaciones",
                        "/api/v1/entradas/notificaciones/*/leer").hasAnyRole("COMPRADOR", "ORGANIZADOR")
                // Compra simulada y consulta de entradas propias.
                .requestMatchers(
                        HttpMethod.POST, "/api/v1/compras"
                ).hasAnyRole("COMPRADOR", "ORGANIZADOR")
                .requestMatchers(
                        HttpMethod.GET,
                        "/api/v1/compras/mis-compras", "/api/v1/entradas/mis-entradas", "/api/v1/entradas/*/qr"
                ).hasAnyRole("COMPRADOR", "ORGANIZADOR")

                // Perfil propio
                .requestMatchers(
                        HttpMethod.GET, "/api/v1/usuarios/perfil"
                ).authenticated()
                .requestMatchers(
                        HttpMethod.PUT,
                        "/api/v1/usuarios/perfil",
                        "/api/v1/usuarios/perfil/password"
                ).authenticated()

                // Ninguna ruta nueva recibe permisos implícitos
                .anyRequest().denyAll()
            )
            .formLogin(AbstractHttpConfigurer::disable)
            .httpBasic(AbstractHttpConfigurer::disable)
            .csrf(AbstractHttpConfigurer::disable)
            .sessionManagement(session -> session
                    .sessionCreationPolicy(SessionCreationPolicy.STATELESS))
            .exceptionHandling(ex -> ex
                    .authenticationEntryPoint(
                            new HttpStatusEntryPoint(HttpStatus.UNAUTHORIZED)))
            .oauth2ResourceServer(oauth2 -> oauth2
                    .jwt(jwt -> jwt.jwtAuthenticationConverter(jwtConverter)));

        return http.build();
    }

    @Bean
    public AuthenticationManager authenticationManager(
            AuthenticationConfiguration configuration) throws Exception {
        return configuration.getAuthenticationManager();
    }
}
