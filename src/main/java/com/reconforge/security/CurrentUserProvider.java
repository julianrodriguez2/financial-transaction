package com.reconforge.security;

import java.util.Optional;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.stereotype.Component;

@Component
public class CurrentUserProvider {

  public Optional<CurrentUser> currentUser() {
    Authentication authentication = SecurityContextHolder.getContext().getAuthentication();
    if (authentication == null || !authentication.isAuthenticated()) {
      return Optional.empty();
    }
    return authentication.getPrincipal() instanceof CurrentUser currentUser
        ? Optional.of(currentUser)
        : Optional.empty();
  }

  public CurrentUser requireCurrentUser() {
    return currentUser()
        .orElseThrow(() -> new IllegalStateException("No authenticated user is available."));
  }
}
