package dev.gad.helpdesk.gateway;

import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.Map;

@RestController
public class GatewayHealthController {
    @GetMapping("/internal/health")
    public Map<String, String> health() {
        return Map.of("status", "UP");
    }
}
