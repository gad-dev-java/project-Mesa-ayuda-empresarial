package dev.gad.helpdesk.ticket.infrastructure.adapters.in.rest;

import dev.gad.helpdesk.ticket.infrastructure.adapters.in.rest.dto.response.SessionResponse;

import org.springframework.security.core.Authentication;
import org.springframework.security.core.GrantedAuthority;
import org.springframework.security.oauth2.server.resource.authentication.JwtAuthenticationToken;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;
import java.util.Objects;

@RestController
public class SessionController {
    @GetMapping("/api/v1/session")
    public SessionResponse currentSession(Authentication authentication) {
        JwtAuthenticationToken token = (JwtAuthenticationToken) authentication;
        List<String> roles =
                token.getAuthorities().stream()
                        .map(GrantedAuthority::getAuthority)
                        .filter(Objects::nonNull)
                        .filter(role -> role.startsWith("ROLE_"))
                        .map(role -> role.substring(5))
                        .sorted()
                        .toList();
        return new SessionResponse(token.getToken().getSubject(), roles);
    }
}
