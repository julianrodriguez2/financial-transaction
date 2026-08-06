package com.reconforge.importing.application;

import static org.assertj.core.api.Assertions.assertThatCode;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.ZoneOffset;
import org.junit.jupiter.api.Test;

class UploadRateLimiterTest {

  @Test
  void limitsRequestsWithinTheConfiguredWindow() {
    UploadRateLimiter limiter =
        new UploadRateLimiter(
            new UploadRateLimitProperties(1, Duration.ofMinutes(1)),
            Clock.fixed(Instant.parse("2026-08-05T00:00:00Z"), ZoneOffset.UTC));

    assertThatCode(() -> limiter.check("user:one")).doesNotThrowAnyException();
    assertThatThrownBy(() -> limiter.check("user:one"))
        .isInstanceOf(UploadRateLimitExceededException.class);
  }
}
