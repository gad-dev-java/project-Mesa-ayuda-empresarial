package dev.gad.helpdesk.auth;

import static org.junit.jupiter.api.Assertions.assertEquals;

import org.junit.jupiter.api.Test;
import org.springframework.security.oauth2.jwt.Jwt;

import java.time.Instant;
import java.util.List;
import java.util.Map;

class SecurityConfigurationTest {
    @Test
    void onlyApplicationRealmRolesBecomeAuthorities() {
        Jwt jwt =
                new Jwt(
                        "token",
                        Instant.now(),
                        Instant.now().plusSeconds(60),
                        Map.of("alg", "none"),
                        Map.of(
                                "sub",
                                "user-id",
                                "realm_access",
                                Map.of("roles", List.of("EMPLEADO", "offline_access"))));
        var authentication = new SecurityConfiguration().jwtAuthenticationConverter().convert(jwt);
        assertEquals(
                List.of("ROLE_EMPLEADO"),
                authentication.getAuthorities().stream()
                        .map(authority -> authority.getAuthority())
                        .filter(authority -> authority.startsWith("ROLE_"))
                        .toList());
    }
}
