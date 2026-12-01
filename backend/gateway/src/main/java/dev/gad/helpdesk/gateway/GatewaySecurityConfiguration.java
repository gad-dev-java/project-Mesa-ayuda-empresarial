package dev.gad.helpdesk.gateway;

import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.http.HttpMethod;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.server.reactive.ServerHttpResponse;
import org.springframework.security.config.web.server.ServerHttpSecurity;
import org.springframework.security.core.GrantedAuthority;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.security.oauth2.server.resource.authentication.JwtAuthenticationConverter;
import org.springframework.security.oauth2.server.resource.authentication.ReactiveJwtAuthenticationConverterAdapter;
import org.springframework.security.web.server.SecurityWebFilterChain;
import org.springframework.security.web.server.ServerAuthenticationEntryPoint;
import org.springframework.security.web.server.authorization.ServerAccessDeniedHandler;
import org.springframework.web.cors.CorsConfiguration;
import org.springframework.web.cors.reactive.CorsConfigurationSource;
import org.springframework.web.cors.reactive.UrlBasedCorsConfigurationSource;

import reactor.core.publisher.Mono;

import java.nio.charset.StandardCharsets;
import java.time.Instant;
import java.util.Collection;
import java.util.List;
import java.util.Map;

@Configuration
public class GatewaySecurityConfiguration {
    @Bean
    SecurityWebFilterChain securityWebFilterChain(ServerHttpSecurity http) {
        JwtAuthenticationConverter converter = new JwtAuthenticationConverter();
        converter.setJwtGrantedAuthoritiesConverter(GatewaySecurityConfiguration::realmRoles);

        return http.csrf(ServerHttpSecurity.CsrfSpec::disable)
                .cors(cors -> cors.configurationSource(corsConfigurationSource()))
                .authorizeExchange(exchanges ->
                        exchanges
                                .pathMatchers(HttpMethod.OPTIONS, "/**")
                                .permitAll()
                                .pathMatchers("/internal/health")
                                .permitAll()
                                .anyExchange()
                                .hasAnyRole("EMPLEADO", "TECNICO", "ADMIN"))
                .oauth2ResourceServer(oauth ->
                        oauth.jwt(jwt ->
                                        jwt.jwtAuthenticationConverter(
                                                new ReactiveJwtAuthenticationConverterAdapter(
                                                        converter)))
                                .authenticationEntryPoint(unauthorized()))
                .exceptionHandling(errors -> errors.accessDeniedHandler(forbidden()))
                .build();
    }

    @Bean
    CorsConfigurationSource corsConfigurationSource() {
        CorsConfiguration config = new CorsConfiguration();
        config.setAllowedOrigins(List.of("http://localhost:4200"));
        config.setAllowedMethods(List.of("GET", "POST", "PATCH", "OPTIONS"));
        config.setAllowedHeaders(List.of("Authorization", "Content-Type"));
        UrlBasedCorsConfigurationSource source = new UrlBasedCorsConfigurationSource();
        source.registerCorsConfiguration("/api/**", config);
        return source;
    }

    private static Collection<GrantedAuthority> realmRoles(Jwt jwt) {
        Object claim = jwt.getClaim("realm_access");
        if (!(claim instanceof Map<?, ?> access)
                || !(access.get("roles") instanceof List<?> roles)) {
            return List.of();
        }
        return roles.stream()
                .filter(String.class::isInstance)
                .map(String.class::cast)
                .filter(role -> List.of("EMPLEADO", "TECNICO", "ADMIN").contains(role))
                .map(role -> (GrantedAuthority) new SimpleGrantedAuthority("ROLE_" + role))
                .toList();
    }

    private static ServerAuthenticationEntryPoint unauthorized() {
        return (exchange, error) ->
                writeError(
                        exchange.getResponse(),
                        HttpStatus.UNAUTHORIZED,
                        "UNAUTHORIZED",
                        "Token ausente o inválido");
    }

    private static ServerAccessDeniedHandler forbidden() {
        return (exchange, error) ->
                writeError(
                        exchange.getResponse(),
                        HttpStatus.FORBIDDEN,
                        "FORBIDDEN",
                        "Permiso insuficiente");
    }

    private static Mono<Void> writeError(
            ServerHttpResponse response, HttpStatus status, String code, String message) {
        response.setStatusCode(status);
        response.getHeaders().setContentType(MediaType.APPLICATION_JSON);
        byte[] body =
                ("{\"code\":\""
                                + code
                                + "\",\"message\":\""
                                + message
                                + "\",\"timestamp\":\""
                                + Instant.now()
                                + "\"}")
                        .getBytes(StandardCharsets.UTF_8);
        return response.writeWith(Mono.just(response.bufferFactory().wrap(body)));
    }
}
