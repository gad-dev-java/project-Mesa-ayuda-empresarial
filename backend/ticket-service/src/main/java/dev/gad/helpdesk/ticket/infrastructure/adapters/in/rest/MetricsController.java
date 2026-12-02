package dev.gad.helpdesk.ticket.infrastructure.adapters.in.rest;

import dev.gad.helpdesk.ticket.application.port.in.QueryMetricsUseCase;
import dev.gad.helpdesk.ticket.infrastructure.adapters.in.rest.dto.response.MetricsOverviewResponse;
import java.time.LocalDate;
import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/v1/metrics")
public class MetricsController {
    private final QueryMetricsUseCase metrics;
    private final MetricsWebMapper mapper;

    public MetricsController(QueryMetricsUseCase metrics, MetricsWebMapper mapper) {
        this.metrics = metrics;
        this.mapper = mapper;
    }

    @GetMapping("/overview")
    public MetricsOverviewResponse overview(
            @RequestParam @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate from,
            @RequestParam @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate to,
            Authentication authentication) {
        return mapper.toResponse(metrics.overview(from, to, JwtPrincipal.roles(authentication)));
    }
}
