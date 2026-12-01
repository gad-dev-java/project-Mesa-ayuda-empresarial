package dev.gad.helpdesk.ticket.infrastructure.config;

import org.springframework.boot.context.properties.ConfigurationProperties;

@ConfigurationProperties(prefix = "helpdesk.directory")
public record DirectoryProperties(String url, String realm, String clientId, String clientSecret) {}
