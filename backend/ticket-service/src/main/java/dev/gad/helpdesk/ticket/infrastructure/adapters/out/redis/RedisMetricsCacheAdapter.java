package dev.gad.helpdesk.ticket.infrastructure.adapters.out.redis;

import dev.gad.helpdesk.ticket.application.dto.MetricsOverviewView;
import dev.gad.helpdesk.ticket.application.port.out.MetricsCachePort;
import java.time.Duration;
import java.time.LocalDate;
import java.util.Optional;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.stereotype.Repository;
import tools.jackson.databind.ObjectMapper;

@Repository
public class RedisMetricsCacheAdapter implements MetricsCachePort {
    private static final Duration TTL = Duration.ofSeconds(60);
    private final StringRedisTemplate redis;
    private final ObjectMapper json;

    public RedisMetricsCacheAdapter(StringRedisTemplate redis, ObjectMapper json) {
        this.redis = redis;
        this.json = json;
    }

    @Override
    public Optional<MetricsOverviewView> find(long revision, LocalDate from, LocalDate to) {
        String value = redis.opsForValue().get(key(revision, from, to));
        return value == null ? Optional.empty() : Optional.of(json.readValue(value, MetricsOverviewView.class));
    }

    @Override
    public void save(long revision, LocalDate from, LocalDate to, MetricsOverviewView value) {
        redis.opsForValue().set(key(revision, from, to), json.writeValueAsString(value), TTL);
    }

    private static String key(long revision, LocalDate from, LocalDate to) {
        return "metrics:overview:v1:" + revision + ":" + from + ":" + to;
    }
}
