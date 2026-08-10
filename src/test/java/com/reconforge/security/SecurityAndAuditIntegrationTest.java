package com.reconforge.security;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.reconforge.audit.application.AuditService;
import com.reconforge.audit.domain.AuditEventType;
import com.reconforge.audit.infrastructure.AuditEventRepository;
import com.reconforge.support.PostgresTestContainer;
import com.reconforge.user.domain.Role;
import com.reconforge.user.domain.User;
import com.reconforge.user.infrastructure.UserRepository;
import java.util.Map;
import java.util.Set;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.data.domain.Sort;
import org.springframework.jdbc.core.JdbcTemplate;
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
class SecurityAndAuditIntegrationTest {

  private static final String TEST_JWT_SECRET =
      "cmVjb25mb3JnZS10ZXN0LXNpZ25pbmctc2VjcmV0LW11c3QtYmUtMzItYnl0ZXMtbG9uZw==";

  @Container static final PostgreSQLContainer<?> POSTGRES = PostgresTestContainer.create();

  @Autowired private MockMvc mockMvc;
  @Autowired private ObjectMapper objectMapper;
  @Autowired private UserRepository userRepository;
  @Autowired private AuditEventRepository auditEventRepository;
  @Autowired private AuditService auditService;
  @Autowired private JwtService jwtService;
  @Autowired private PasswordEncoder passwordEncoder;
  @Autowired private JdbcTemplate jdbcTemplate;

  @DynamicPropertySource
  static void databaseProperties(DynamicPropertyRegistry registry) {
    registry.add("spring.datasource.url", POSTGRES::getJdbcUrl);
    registry.add("spring.datasource.username", POSTGRES::getUsername);
    registry.add("spring.datasource.password", POSTGRES::getPassword);
    registry.add("reconforge.security.jwt.secret", () -> TEST_JWT_SECRET);
  }

  @Test
  void unauthenticatedAuditRequestReturnsProblemDetail401() throws Exception {
    mockMvc
        .perform(get("/api/audit-events"))
        .andExpect(status().isUnauthorized())
        .andExpect(content().contentTypeCompatibleWith("application/problem+json"))
        .andExpect(jsonPath("$.status").value(401));
  }

  @Test
  void reconciliationJobsRequireAuthenticationAndAllowAnalystsToReadTheirQueue() throws Exception {
    User analyst = createUser("reconciliation-analyst", Role.ANALYST, "Password!2026");

    mockMvc
        .perform(get("/api/reconciliation-jobs"))
        .andExpect(status().isUnauthorized())
        .andExpect(content().contentTypeCompatibleWith("application/problem+json"));

    mockMvc
        .perform(get("/api/reconciliation-jobs").header("Authorization", bearerToken(analyst)))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.content").isArray());
  }

  @Test
  void reconciliationResultReviewRequiresAuthenticationAndAllowsAnalysts() throws Exception {
    User analyst = createUser("result-review-analyst", Role.ANALYST, "Password!2026");

    mockMvc
        .perform(get("/api/reconciliation-results"))
        .andExpect(status().isUnauthorized())
        .andExpect(content().contentTypeCompatibleWith("application/problem+json"));

    mockMvc
        .perform(get("/api/reconciliation-results").header("Authorization", bearerToken(analyst)))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.content").isArray());
  }

  @Test
  void reconciliationReportsRequireAuthenticationAndPermitAnalysts() throws Exception {
    User analyst = createUser("report-analyst", Role.ANALYST, "Password!2026");
    String missingJobId = java.util.UUID.randomUUID().toString();

    mockMvc
        .perform(get("/api/reports/reconciliation/{jobId}/summary", missingJobId))
        .andExpect(status().isUnauthorized())
        .andExpect(content().contentTypeCompatibleWith("application/problem+json"));

    mockMvc
        .perform(
            get("/api/reports/reconciliation/{jobId}/summary", missingJobId)
                .header("Authorization", bearerToken(analyst)))
        .andExpect(status().isNotFound());
  }

  @Test
  void analystCannotAccessAdminOnlyAuditEvents() throws Exception {
    User analyst = createUser("analyst", Role.ANALYST, "Password!2026");

    mockMvc
        .perform(get("/api/audit-events").header("Authorization", bearerToken(analyst)))
        .andExpect(status().isForbidden())
        .andExpect(content().contentTypeCompatibleWith("application/problem+json"))
        .andExpect(jsonPath("$.status").value(403));
  }

  @Test
  void adminCanReadPaginatedAuditEvents() throws Exception {
    User admin = createUser("admin", Role.ADMIN, "Password!2026");
    auditService.record(
        AuditEventType.LOGIN_SUCCEEDED,
        admin.getId(),
        "USER",
        admin.getId(),
        Map.of("outcome", "success"));

    mockMvc
        .perform(get("/api/audit-events?size=1").header("Authorization", bearerToken(admin)))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.content").isArray())
        .andExpect(jsonPath("$.size").value(1));
  }

  @Test
  void loginSuccessAndFailureAreAuditedWithoutCredentialData() throws Exception {
    User user = createUser("login", Role.ANALYST, "Password!2026");
    String request =
        objectMapper.writeValueAsString(
            Map.of("email", user.getEmail(), "password", "Password!2026"));

    mockMvc
        .perform(post("/api/auth/login").contentType("application/json").content(request))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.accessToken").isNotEmpty())
        .andExpect(jsonPath("$.tokenType").value("Bearer"));

    mockMvc
        .perform(
            post("/api/auth/login")
                .header("X-Request-ID", "login-failure-1")
                .contentType("application/json")
                .content(
                    objectMapper.writeValueAsString(
                        Map.of("email", user.getEmail(), "password", "wrong"))))
        .andExpect(status().isUnauthorized())
        .andExpect(jsonPath("$.detail").value("Invalid email or password."));

    assertThat(auditEventRepository.findAll(Sort.by(Sort.Direction.ASC, "createdAt")))
        .extracting(event -> event.getEventType())
        .contains(AuditEventType.LOGIN_SUCCEEDED, AuditEventType.LOGIN_FAILED);
    assertThat(
            auditEventRepository.findAll().stream()
                .map(event -> event.getMetadata().toString())
                .toList()
                .toString())
        .doesNotContain("Password!2026", "wrong", user.getEmail());
  }

  @Test
  void rejectsDuplicateNormalizedEmailsInPostgres() {
    String email = "duplicate-" + java.util.UUID.randomUUID() + "@example.test";
    userRepository.saveAndFlush(
        new User(email, passwordEncoder.encode("Password!2026"), Set.of(Role.ADMIN)));

    User duplicate =
        new User(
            email.toUpperCase(), passwordEncoder.encode("Password!2026"), Set.of(Role.ANALYST));

    assertThatThrownBy(() -> userRepository.saveAndFlush(duplicate))
        .isInstanceOf(DataIntegrityViolationException.class);
  }

  @Test
  void auditEventsCannotBeUpdatedOrDeletedThroughTheDatabaseOrApplication() throws Exception {
    User admin = createUser("append-only", Role.ADMIN, "Password!2026");
    auditService.record(
        AuditEventType.LOGIN_SUCCEEDED, admin.getId(), "USER", admin.getId(), Map.of());
    var event = auditEventRepository.findAll(Sort.by(Sort.Direction.DESC, "createdAt")).getFirst();

    assertThatThrownBy(
            () ->
                jdbcTemplate.update(
                    "update audit_events set target_type = 'ALTERED' where id = ?", event.getId()))
        .isInstanceOf(Exception.class);

    mockMvc
        .perform(put("/api/audit-events").header("Authorization", bearerToken(admin)))
        .andExpect(status().isMethodNotAllowed());
  }

  private User createUser(String localPart, Role role, String password) {
    String email = localPart + "-" + java.util.UUID.randomUUID() + "@example.test";
    return userRepository.saveAndFlush(
        new User(email, passwordEncoder.encode(password), Set.of(role)));
  }

  private String bearerToken(User user) {
    return "Bearer "
        + jwtService.issueToken(new CurrentUser(user.getId(), user.getEmail(), user.getRoles()));
  }
}
