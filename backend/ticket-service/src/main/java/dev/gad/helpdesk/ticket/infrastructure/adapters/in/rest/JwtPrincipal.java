package dev.gad.helpdesk.ticket.infrastructure.adapters.in.rest;

import dev.gad.helpdesk.ticket.application.exception.TicketFailure;

import org.springframework.security.core.Authentication;
import org.springframework.security.core.GrantedAuthority;
import org.springframework.security.oauth2.server.resource.authentication.JwtAuthenticationToken;

import java.util.Objects;
import java.util.Set;
import java.util.UUID;
import java.util.stream.Collectors;

public final class JwtPrincipal {
    private JwtPrincipal() {}

    public static UUID id(Authentication authentication) {
        try {
            return UUID.fromString(
                    Objects.requireNonNull(((JwtAuthenticationToken) authentication).getToken().getSubject()));
        } catch (IllegalArgumentException | ClassCastException | NullPointerException error) {
            throw TicketFailure.invalidRequester();
        }
    }

    public static Set<String> roles(Authentication authentication) {
        return authentication.getAuthorities().stream()
                .map(GrantedAuthority::getAuthority)
                .filter(Objects::nonNull)
                .filter(authority -> authority.startsWith("ROLE_"))
                .map(authority -> authority.substring(5))
                .collect(Collectors.toUnmodifiableSet());
    }
}
