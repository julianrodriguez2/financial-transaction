package com.reconforge.security.authentication;

import com.reconforge.audit.application.AuditService;
import com.reconforge.audit.domain.AuditEventType;
import com.reconforge.security.CurrentUser;
import com.reconforge.security.JwtProperties;
import com.reconforge.security.JwtService;
import com.reconforge.user.domain.User;
import com.reconforge.user.infrastructure.UserRepository;
import java.time.Clock;
import java.time.Instant;
import java.util.Map;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;

@Service
public class AuthService {

  private final UserRepository userRepository;
  private final PasswordEncoder passwordEncoder;
  private final JwtService jwtService;
  private final JwtProperties jwtProperties;
  private final AuditService auditService;
  private final Clock clock;

  public AuthService(
      UserRepository userRepository,
      PasswordEncoder passwordEncoder,
      JwtService jwtService,
      JwtProperties jwtProperties,
      AuditService auditService,
      Clock clock) {
    this.userRepository = userRepository;
    this.passwordEncoder = passwordEncoder;
    this.jwtService = jwtService;
    this.jwtProperties = jwtProperties;
    this.auditService = auditService;
    this.clock = clock;
  }

  public LoginResult login(String email, String password) {
    String normalizedEmail = User.normalizeEmail(email);
    User user = userRepository.findByEmailNormalized(normalizedEmail).orElse(null);
    if (user == null
        || !user.isEnabled()
        || !passwordEncoder.matches(password, user.getPasswordHash())) {
      auditService.record(
          AuditEventType.LOGIN_FAILED,
          null,
          "AUTHENTICATION",
          null,
          Map.of("email", normalizedEmail));
      throw new InvalidCredentialsException();
    }

    CurrentUser currentUser =
        new CurrentUser(user.getId(), user.getEmailNormalized(), user.getRoles());
    auditService.record(
        AuditEventType.LOGIN_SUCCEEDED,
        user.getId(),
        "USER",
        user.getId(),
        Map.of("outcome", "success"));
    Instant expiresAt = clock.instant().plus(jwtProperties.accessTokenTtl());
    return new LoginResult(jwtService.issueToken(currentUser), expiresAt, currentUser);
  }

  public record LoginResult(String accessToken, Instant expiresAt, CurrentUser user) {}
}
