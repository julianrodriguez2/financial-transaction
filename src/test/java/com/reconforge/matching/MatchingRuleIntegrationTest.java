package com.reconforge.matching;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.fasterxml.jackson.databind.json.JsonMapper;
import com.reconforge.audit.domain.AuditEventType;
import com.reconforge.audit.infrastructure.AuditEventRepository;
import com.reconforge.matching.infrastructure.MatchingRuleRepository;
import com.reconforge.matching.infrastructure.MatchingRuleSnapshotRepository;
import com.reconforge.security.CurrentUser;
import com.reconforge.security.JwtService;
import com.reconforge.support.PostgresTestContainer;
import com.reconforge.user.domain.Role;
import com.reconforge.user.domain.User;
import com.reconforge.user.infrastructure.UserRepository;
import java.util.Set;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.test.web.servlet.MockMvc;
import org.testcontainers.containers.PostgreSQLContainer;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;

@SpringBootTest
@AutoConfigureMockMvc
@Testcontainers
class MatchingRuleIntegrationTest {

  private static final String TEST_JWT_SECRET =
      "cmVjb25mb3JnZS10ZXN0LXNpZ25pbmctc2VjcmV0LW11c3QtYmUtMzItYnl0ZXMtbG9uZw==";

  @Container static final PostgreSQLContainer<?> POSTGRES = PostgresTestContainer.create();

  @Autowired private MockMvc mockMvc;
  @Autowired private UserRepository userRepository;
  @Autowired private PasswordEncoder passwordEncoder;
  @Autowired private JwtService jwtService;
  @Autowired private MatchingRuleRepository matchingRuleRepository;
  @Autowired private MatchingRuleSnapshotRepository snapshotRepository;
  @Autowired private AuditEventRepository auditEventRepository;

  @DynamicPropertySource
  static void properties(DynamicPropertyRegistry registry) {
    registry.add("spring.datasource.url", POSTGRES::getJdbcUrl);
    registry.add("spring.datasource.username", POSTGRES::getUsername);
    registry.add("spring.datasource.password", POSTGRES::getPassword);
    registry.add("reconforge.security.jwt.secret", () -> TEST_JWT_SECRET);
  }

  @Test
  void restrictsRuleManagementToAdminsAndCreatesVersionedImmutableSnapshots() throws Exception {
    User analyst = createUser(Role.ANALYST);
    User admin = createUser(Role.ADMIN);
    String payload = rulePayload("default-" + UUID.randomUUID());

    mockMvc
        .perform(get("/api/matching-rules").header("Authorization", bearer(analyst)))
        .andExpect(status().isForbidden());
    String created =
        mockMvc
            .perform(
                post("/api/matching-rules")
                    .header("Authorization", bearer(admin))
                    .contentType("application/json")
                    .content(payload))
            .andExpect(status().isCreated())
            .andExpect(jsonPath("$.ruleVersion").value(1))
            .andReturn()
            .getResponse()
            .getContentAsString();
    UUID firstRuleId =
        UUID.fromString(JsonMapper.builder().build().readTree(created).path("id").asText());

    mockMvc
        .perform(
            patch("/api/matching-rules/{id}", firstRuleId)
                .header("Authorization", bearer(admin))
                .contentType("application/json")
                .content(payload))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.ruleVersion").value(2));

    assertThat(matchingRuleRepository.findAllByEnabledTrueOrderByNameAsc())
        .singleElement()
        .extracting(rule -> rule.getRuleVersion())
        .isEqualTo(2);
    assertThat(snapshotRepository.count()).isEqualTo(2);
    assertThat(auditEventRepository.findAll())
        .extracting(event -> event.getEventType())
        .contains(AuditEventType.MATCHING_RULE_CREATED, AuditEventType.MATCHING_RULE_REVISED);
  }

  private User createUser(Role role) {
    return userRepository.saveAndFlush(
        new User(
            role.name().toLowerCase() + "-" + UUID.randomUUID() + "@example.test",
            passwordEncoder.encode("Password!2026"),
            Set.of(role)));
  }

  private String bearer(User user) {
    return "Bearer "
        + jwtService.issueToken(new CurrentUser(user.getId(), user.getEmail(), user.getRoles()));
  }

  private String rulePayload(String name) {
    return """
        {"name":"%s","dateToleranceDays":2,"amountTolerance":0.5000,
        "idWeight":40.00,"referenceWeight":30.00,"amountWeight":20.00,
        "dateWeight":10.00,"probableThreshold":75.00}
        """
        .formatted(name);
  }
}
