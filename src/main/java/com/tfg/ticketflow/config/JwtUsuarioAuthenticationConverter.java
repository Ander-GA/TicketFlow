package com.tfg.ticketflow.config;

import java.util.List;

import org.springframework.core.convert.converter.Converter;
import org.springframework.security.authentication.AbstractAuthenticationToken;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.security.oauth2.server.resource.InvalidBearerTokenException;
import org.springframework.security.oauth2.server.resource.authentication.JwtAuthenticationToken;
import org.springframework.stereotype.Component;

import com.tfg.ticketflow.entity.Usuario;
import com.tfg.ticketflow.repository.UsuarioRepository;

@Component
public class JwtUsuarioAuthenticationConverter implements Converter<Jwt, AbstractAuthenticationToken> {

        private final UsuarioRepository usuarioRepository;

        public JwtUsuarioAuthenticationConverter(
                UsuarioRepository usuarioRepository) {

                this.usuarioRepository = usuarioRepository;
        }

        @Override
        public AbstractAuthenticationToken convert(Jwt jwt) {

                // Obtener el email incluido en el JWT
                String email = jwt.getSubject();

                if (email == null || email.isBlank()) {
                throw new InvalidBearerTokenException(
                        "El token no contiene un usuario válido.");
                }

                // Comprobar que el usuario todavía existe
                Usuario usuario = usuarioRepository.findByEmail(email)
                        .orElseThrow(() -> new InvalidBearerTokenException(
                                "La cuenta asociada al token no existe."));

                // Comprobar que la cuenta sigue activa
                if (!Boolean.TRUE.equals(usuario.getActivo())) {
                throw new InvalidBearerTokenException(
                        "La cuenta está desactivada.");
                }

                Object version = jwt.getClaims().get("vs");
                long versionToken = version instanceof Number n ? n.longValue() : 0L;
                if (versionToken != usuario.getVersionSesion()) {
                    throw new InvalidBearerTokenException("La sesión ha sido revocada.");
                }

                // Comparar el rol original del JWT con el rol actual
                String rolToken = jwt.getClaimAsString("rol");

                if (usuario.getRol() == null
                        || !usuario.getRol().name().equals(rolToken)) {

                throw new InvalidBearerTokenException(
                        "Los permisos han cambiado. Inicia sesión nuevamente.");
                }

                // Conceder únicamente el rol vigente en MySQL
                return new JwtAuthenticationToken(
                        jwt,
                        List.of(new SimpleGrantedAuthority(
                                "ROLE_" + usuario.getRol().name())),
                        usuario.getEmail()
                );
        }
}
