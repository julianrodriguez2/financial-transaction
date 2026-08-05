package com.reconforge.security;

import static org.assertj.core.api.Assertions.assertThat;

import com.reconforge.user.domain.Role;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.Set;
import java.util.UUID;
import org.junit.jupiter.api.Test;

class JwtServiceTest {

  private static final String SECRET =
      "cmVjb25mb3JnZS10ZXN0LXNpZ25pbmctc2VjcmV0LW11c3QtYmUtMzItYnl0ZXMtbG9uZw==";
  private static final Instant NOW = Instant.parse("2026-08-05T00:00:00Z");
  private static final CurrentUser USER =
      new CurrentUser(UUID.randomUUID(), "admin@reconforge.local", Set.of(Role.ADMIN));

  @Test
  void issuesAndValidatesToken() {
    JwtService service = jwtService(NOW, Duration.ofMinutes(15));

    String token = service.issueToken(USER);

    assertThat(service.validate(token)).contains(USER);
  }

  @Test
  void rejectsExpiredToken() {
    JwtService issuer = jwtService(NOW, Duration.ofSeconds(30));
    String token = issuer.issueToken(USER);
    JwtService validator = jwtService(NOW.plusSeconds(31), Duration.ofMinutes(15));

    assertThat(validator.validate(token)).isEmpty();
  }

  @Test
  void rejectsInvalidToken() {
    assertThat(jwtService(NOW, Duration.ofMinutes(15)).validate("not-a-jwt")).isEmpty();
  }

  private JwtService jwtService(Instant now, Duration ttl) {
    return new JwtService(
        new JwtProperties("reconforge", SECRET, ttl), Clock.fixed(now, ZoneOffset.UTC));
  }
}
