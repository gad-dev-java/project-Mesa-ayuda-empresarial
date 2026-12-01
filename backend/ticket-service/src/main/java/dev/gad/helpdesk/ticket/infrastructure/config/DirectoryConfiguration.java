package dev.gad.helpdesk.ticket.infrastructure.config;

import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.context.annotation.Configuration;

@Configuration
@EnableConfigurationProperties(DirectoryProperties.class)
public class DirectoryConfiguration {}
