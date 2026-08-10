package com.reconforge.security;

import com.reconforge.user.domain.Role;
import io.jsonwebtoken.Claims;
import io.jsonwebtoken.JwtException;
import io.jsonwebtoken.Jwts;
import io.jsonwebtoken.io.Decoders;
import io.jsonwebtoken.security.Keys;
import java.time.Clock;
import java.time.Instant;
import java.util.Date;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import javax.crypto.SecretKey;
import org.springframework.stereotype.Service;

@Service
public class JwtService {

  private final JwtProperties properties;
  private final Clock clock;
  private final SecretKey signingKey;

  public JwtService(JwtProperties properties, Clock clock) {
    this.properties = properties;
    this.clock = clock;
    this.signingKey = createSigningKey(properties.secret());
  }

  public String issueToken(CurrentUser user) {
    Instant issuedAt = clock.instant();
    Instant expiresAt = issuedAt.plus(properties.accessTokenTtl());
    return Jwts.builder()
        .issuer(properties.issuer())
        .subject(user.id().toString())
        .claim("email", user.email())
        .claim("roles", user.roles().stream().map(Role::name).sorted().toList())
        .issuedAt(Date.from(issuedAt))
        .expiration(Date.from(expiresAt))
        .signWith(signingKey)
        .compact();
  }

  public Optional<CurrentUser> validate(String token) {
    try {
      Claims claims =
          Jwts.parser()
              .verifyWith(signingKey)
              .requireIssuer(properties.issuer())
              .clock(() -> Date.from(clock.instant()))
              .build()
              .parseSignedClaims(token)
              .getPayload();
      return Optional.of(
          new CurrentUser(
              UUID.fromString(claims.getSubject()),
              claims.get("email", String.class),
              rolesFrom(claims.get("roles", List.class))));
    } catch (JwtException | IllegalArgumentException exception) {
      return Optional.empty();
    }
  }

  private SecretKey createSigningKey(String base64Secret) {
    byte[] decodedSecret = Decoders.BASE64.decode(base64Secret);
    if (decodedSecret.length < 32) {
      throw new IllegalStateException("JWT signing secret must be at least 256 bits.");
    }
    return Keys.hmacShaKeyFor(decodedSecret);
  }

  private Set<Role> rolesFrom(List<?> roleNames) {
    if (roleNames == null) {
      throw new IllegalArgumentException("JWT roles claim is required.");
    }
    return roleNames.stream()
        .map(String::valueOf)
        .map(Role::valueOf)
        .collect(java.util.stream.Collectors.toUnmodifiableSet());
  }
}
