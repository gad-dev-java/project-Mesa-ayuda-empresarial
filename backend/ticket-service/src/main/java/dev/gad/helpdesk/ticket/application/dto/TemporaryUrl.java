package dev.gad.helpdesk.ticket.application.dto;

import java.net.URI;
import java.time.Instant;
import java.util.Map;

public record TemporaryUrl(URI url, Map<String, String> headers, Instant expiresAt) {}
