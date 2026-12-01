package dev.gad.helpdesk.ticket.infrastructure.adapters.out.keycloak.dto;

import java.util.UUID;

public record KeycloakUserResponse(
        UUID id, String username, String firstName, String lastName, Boolean enabled) {
    public String displayName() {
        String name = ((firstName == null ? "" : firstName) + " "
                + (lastName == null ? "" : lastName)).trim();
        return name.isEmpty() ? username : name;
    }
}
