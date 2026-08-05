package com.reconforge.security.api;

import com.reconforge.security.authentication.AuthService;
import jakarta.validation.Valid;
import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;
import java.time.Instant;
import java.util.Set;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/auth")
public class AuthController {

  private final AuthService authService;

  public AuthController(AuthService authService) {
    this.authService = authService;
  }

  @PostMapping("/login")
  @ResponseStatus(HttpStatus.OK)
  public LoginResponse login(@Valid @RequestBody LoginRequest request) {
    AuthService.LoginResult result = authService.login(request.email(), request.password());
    return new LoginResponse(
        result.accessToken(),
        "Bearer",
        result.expiresAt(),
        new AuthenticatedUserResponse(
            result.user().id(),
            result.user().email(),
            result.user().roles().stream()
                .map(role -> role.name())
                .collect(java.util.stream.Collectors.toUnmodifiableSet())));
  }

  public record LoginRequest(@Email @NotBlank String email, @NotBlank String password) {}

  public record LoginResponse(
      String accessToken, String tokenType, Instant expiresAt, AuthenticatedUserResponse user) {}

  public record AuthenticatedUserResponse(java.util.UUID id, String email, Set<String> roles) {}
}
