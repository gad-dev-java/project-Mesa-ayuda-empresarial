package dev.gad.helpdesk.ticket.infrastructure.adapters.out.keycloak;

import dev.gad.helpdesk.ticket.application.dto.Technician;
import dev.gad.helpdesk.ticket.application.exception.TicketFailure;
import dev.gad.helpdesk.ticket.application.port.out.TechnicianDirectoryPort;
import dev.gad.helpdesk.ticket.infrastructure.adapters.out.keycloak.dto.KeycloakUserResponse;
import dev.gad.helpdesk.ticket.infrastructure.config.DirectoryProperties;

import org.springframework.http.MediaType;
import org.springframework.stereotype.Repository;
import org.springframework.util.LinkedMultiValueMap;
import org.springframework.web.client.RestClient;
import org.springframework.web.client.RestClientException;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.Comparator;
import java.util.List;
import java.util.Map;
import java.util.UUID;

@Repository
public class KeycloakTechnicianDirectoryAdapter implements TechnicianDirectoryPort {
    private static final int PAGE_SIZE = 100;

    private final RestClient http;
    private final DirectoryProperties properties;

    public KeycloakTechnicianDirectoryAdapter(DirectoryProperties properties) {
        this.properties = properties;
        this.http = RestClient.create(properties.url());
    }

    @Override
    public List<Technician> activeTechnicians() {
        try {
            String token = serviceToken();
            List<Technician> result = new ArrayList<>();
            for (int first = 0; ; first += PAGE_SIZE) {
                KeycloakUserResponse[] users =
                        http.get()
                                .uri(
                                        "/admin/realms/{realm}/roles/TECNICO/users?first={first}&max={max}",
                                        properties.realm(), first, PAGE_SIZE)
                                .headers(headers -> headers.setBearerAuth(token))
                                .retrieve()
                                .body(KeycloakUserResponse[].class);
                if (users == null) {
                    throw TicketFailure.directoryUnavailable();
                }
                Arrays.stream(users)
                        .filter(user -> Boolean.TRUE.equals(user.enabled()))
                        .filter(user -> user.id() != null)
                        .map(user -> new Technician(user.id(), user.displayName()))
                        .forEach(result::add);
                if (users.length < PAGE_SIZE) {
                    break;
                }
            }
            return result.stream()
                    .sorted(Comparator.comparing(Technician::displayName)
                            .thenComparing(Technician::id))
                    .toList();
        } catch (RestClientException error) {
            throw TicketFailure.directoryUnavailable();
        }
    }

    @Override
    public boolean isActiveTechnician(UUID userId) {
        return activeTechnicians().stream().anyMatch(user -> user.id().equals(userId));
    }

    private String serviceToken() {
        if (properties.clientSecret() == null || properties.clientSecret().isBlank()) {
            throw TicketFailure.directoryUnavailable();
        }
        var form = new LinkedMultiValueMap<String, String>();
        form.add("grant_type", "client_credentials");
        form.add("client_id", properties.clientId());
        form.add("client_secret", properties.clientSecret());
        form.add("scope", "kc-admin-api");
        Map<?, ?> response =
                http.post()
                        .uri("/realms/{realm}/protocol/openid-connect/token", properties.realm())
                        .contentType(MediaType.APPLICATION_FORM_URLENCODED)
                        .body(form)
                        .retrieve()
                        .body(Map.class);
        if (response == null || !(response.get("access_token") instanceof String token)
                || token.isBlank()) {
            throw TicketFailure.directoryUnavailable();
        }
        return token;
    }
}
