package com.reconforge.security;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.Test;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.security.crypto.password.PasswordEncoder;

class PasswordEncoderTest {

  private final PasswordEncoder passwordEncoder = new BCryptPasswordEncoder(12);

  @Test
  void hashesAndVerifiesPasswordsWithoutPersistingPlaintext() {
    String password = "SyntheticPassword!2026";

    String hash = passwordEncoder.encode(password);

    assertThat(hash).doesNotContain(password).startsWith("$2");
    assertThat(passwordEncoder.matches(password, hash)).isTrue();
    assertThat(passwordEncoder.matches("wrong-password", hash)).isFalse();
  }
}
