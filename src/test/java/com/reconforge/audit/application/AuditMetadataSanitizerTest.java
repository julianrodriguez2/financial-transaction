package com.reconforge.audit.application;

import static org.assertj.core.api.Assertions.assertThat;

import com.fasterxml.jackson.databind.ObjectMapper;
import java.util.Map;
import org.junit.jupiter.api.Test;

class AuditMetadataSanitizerTest {

  private final AuditMetadataSanitizer sanitizer = new AuditMetadataSanitizer(new ObjectMapper());

  @Test
  void redactsSensitiveValuesAndPreservesSafeMetadata() {
    var sanitized =
        sanitizer.sanitize(
            Map.of(
                "password", "do-not-store",
                "email", "person@example.test",
                "operation", "login",
                "nested", Map.of("accessToken", "do-not-store", "attempt", 1)));

    assertThat(sanitized.path("password").asText()).isEqualTo("[REDACTED]");
    assertThat(sanitized.path("email").asText()).isEqualTo("[REDACTED]");
    assertThat(sanitized.path("operation").asText()).isEqualTo("login");
    assertThat(sanitized.path("nested").path("accessToken").asText()).isEqualTo("[REDACTED]");
    assertThat(sanitized.path("nested").path("attempt").asInt()).isEqualTo(1);
    assertThat(sanitized.toString()).doesNotContain("do-not-store", "person@example.test");
  }
}
