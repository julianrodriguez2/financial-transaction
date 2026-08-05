package com.reconforge.security;

import com.reconforge.user.domain.Role;
import java.util.Set;
import java.util.UUID;

public record CurrentUser(UUID id, String email, Set<Role> roles) {

  public CurrentUser {
    roles = Set.copyOf(roles);
  }
}
