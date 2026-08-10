package com.reconforge.common.api;

import com.reconforge.config.ReconForgeProperties;
import java.time.Instant;
import org.springframework.boot.actuate.health.HealthComponent;
import org.springframework.boot.actuate.health.HealthEndpoint;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/health")
public class HealthController {

  private final HealthEndpoint healthEndpoint;
  private final ReconForgeProperties properties;

  public HealthController(HealthEndpoint healthEndpoint, ReconForgeProperties properties) {
    this.healthEndpoint = healthEndpoint;
    this.properties = properties;
  }

  @GetMapping
  public ResponseEntity<HealthResponse> health() {
    HealthComponent health = healthEndpoint.health();
    HttpStatus status =
        "UP".equals(health.getStatus().getCode()) ? HttpStatus.OK : HttpStatus.SERVICE_UNAVAILABLE;
    return ResponseEntity.status(status)
        .body(
            new HealthResponse(
                health.getStatus().getCode(), properties.api().healthMessage(), Instant.now()));
  }

  public record HealthResponse(String status, String message, Instant timestamp) {}
}
