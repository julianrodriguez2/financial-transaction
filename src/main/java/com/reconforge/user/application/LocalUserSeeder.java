package com.reconforge.user.application;

import com.reconforge.user.domain.Role;
import com.reconforge.user.domain.User;
import com.reconforge.user.infrastructure.UserRepository;
import java.util.Set;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.context.annotation.Profile;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

@Component
@Profile("local")
public class LocalUserSeeder implements ApplicationRunner {

  private final LocalSeedProperties properties;
  private final UserRepository userRepository;
  private final PasswordEncoder passwordEncoder;

  public LocalUserSeeder(
      LocalSeedProperties properties,
      UserRepository userRepository,
      PasswordEncoder passwordEncoder) {
    this.properties = properties;
    this.userRepository = userRepository;
    this.passwordEncoder = passwordEncoder;
  }

  @Override
  @Transactional
  public void run(ApplicationArguments arguments) {
    if (!properties.enabled()) {
      return;
    }
    seed(properties.adminEmail(), properties.adminPassword(), Role.ADMIN);
    seed(properties.analystEmail(), properties.analystPassword(), Role.ANALYST);
  }

  private void seed(String email, String password, Role role) {
    if (userRepository.findByEmailNormalized(User.normalizeEmail(email)).isEmpty()) {
      userRepository.save(new User(email, passwordEncoder.encode(password), Set.of(role)));
    }
  }
}
