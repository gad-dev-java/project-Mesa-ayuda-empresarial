package dev.gad.helpdesk.ticket.application.service;

import static org.junit.jupiter.api.Assertions.assertSame;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import dev.gad.helpdesk.ticket.application.dto.MetricsOverviewView;
import dev.gad.helpdesk.ticket.application.port.out.MetricsCachePort;
import dev.gad.helpdesk.ticket.application.port.out.MetricsStorePort;
import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneOffset;
import java.util.Map;
import java.util.Set;
import org.junit.jupiter.api.Test;

class MetricsServiceTest {
    @Test
    void redisFailureFallsBackToPostgres() {
        MetricsStorePort store = mock(MetricsStorePort.class);
        MetricsCachePort cache = mock(MetricsCachePort.class);
        LocalDate day = LocalDate.of(2026, 1, 1);
        Instant now = Instant.parse("2026-01-02T00:00:00Z");
        var expected = new MetricsOverviewView(now, 0, Map.of(), Map.of(), 0, 0, null);
        when(store.currentRevision()).thenReturn(2L);
        when(cache.find(2L, day, day)).thenThrow(new IllegalStateException("Redis offline"));
        when(store.calculate(eq(day), eq(day), any())).thenReturn(expected);
        MetricsService service = new MetricsService(store, cache, Clock.fixed(now, ZoneOffset.UTC));
        assertSame(expected, service.overview(day, day, Set.of("ADMIN")));
    }
}
