package com.reconforge.reporting;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.asyncDispatch;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.request;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.reconforge.audit.domain.AuditEventType;
import com.reconforge.audit.infrastructure.AuditEventRepository;
import com.reconforge.importing.domain.ColumnMapping;
import com.reconforge.importing.domain.ImportBatch;
import com.reconforge.importing.domain.SourceType;
import com.reconforge.importing.infrastructure.ColumnMappingRepository;
import com.reconforge.importing.infrastructure.ImportBatchRepository;
import com.reconforge.matching.domain.MatchingResultStatus;
import com.reconforge.matching.domain.MatchingRule;
import com.reconforge.matching.domain.MatchingRuleConfig;
import com.reconforge.matching.domain.MatchingRuleSnapshot;
import com.reconforge.matching.infrastructure.MatchingRuleRepository;
import com.reconforge.matching.infrastructure.MatchingRuleSnapshotRepository;
import com.reconforge.reconciliation.domain.ReconciliationJob;
import com.reconforge.reconciliation.domain.ReconciliationResult;
import com.reconforge.reconciliation.infrastructure.ReconciliationJobRepository;
import com.reconforge.reconciliation.infrastructure.ReconciliationResultRepository;
import com.reconforge.security.CurrentUser;
import com.reconforge.security.JwtService;
import com.reconforge.support.PostgresTestContainer;
import com.reconforge.transaction.domain.Transaction;
import com.reconforge.transaction.domain.TransactionProcessingStatus;
import com.reconforge.transaction.infrastructure.TransactionRepository;
import com.reconforge.user.domain.Role;
import com.reconforge.user.domain.User;
import com.reconforge.user.infrastructure.UserRepository;
import java.math.BigDecimal;
import java.time.LocalDate;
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
import org.springframework.test.web.servlet.MvcResult;
import org.testcontainers.containers.PostgreSQLContainer;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;

@SpringBootTest
@AutoConfigureMockMvc
@Testcontainers
class ReconciliationReportIntegrationTest {

  private static final String TEST_JWT_SECRET =
      "cmVjb25mb3JnZS10ZXN0LXNpZ25pbmctc2VjcmV0LW11c3QtYmUtMzItYnl0ZXMtbG9uZw==";

  @Container static final PostgreSQLContainer<?> POSTGRES = PostgresTestContainer.create();

  @Autowired private MockMvc mockMvc;
  @Autowired private ObjectMapper objectMapper;
  @Autowired private UserRepository users;
  @Autowired private PasswordEncoder passwords;
  @Autowired private JwtService jwtService;
  @Autowired private ColumnMappingRepository mappings;
  @Autowired private ImportBatchRepository imports;
  @Autowired private MatchingRuleRepository rules;
  @Autowired private MatchingRuleSnapshotRepository snapshots;
  @Autowired private ReconciliationJobRepository jobs;
  @Autowired private ReconciliationResultRepository results;
  @Autowired private TransactionRepository transactions;
  @Autowired private AuditEventRepository audits;

  @DynamicPropertySource
  static void databaseProperties(DynamicPropertyRegistry registry) {
    registry.add("spring.datasource.url", POSTGRES::getJdbcUrl);
    registry.add("spring.datasource.username", POSTGRES::getUsername);
    registry.add("spring.datasource.password", POSTGRES::getPassword);
    registry.add("reconforge.security.jwt.secret", () -> TEST_JWT_SECRET);
  }

  @Test
  void exportsFormulaSafeCsvAndAuditsTheReportRequest() throws Exception {
    Fixture fixture = fixture();
    String authorization =
        "Bearer "
            + jwtService.issueToken(
                new CurrentUser(
                    fixture.actor().getId(),
                    fixture.actor().getEmail(),
                    fixture.actor().getRoles()));

    mockMvc
        .perform(
            get("/api/reports/reconciliation/{jobId}/summary", fixture.job().getId())
                .header("Authorization", authorization))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.totalResults").value(1))
        .andExpect(jsonPath("$.matchedResults").value(1))
        .andExpect(jsonPath("$.totalMonetaryDifference").value(0));

    MvcResult exportResult =
        mockMvc
            .perform(
                get("/api/reports/reconciliation/{jobId}/export", fixture.job().getId())
                    .header("Authorization", authorization))
            .andExpect(request().asyncStarted())
            .andReturn();
    var response =
        mockMvc
            .perform(asyncDispatch(exportResult))
            .andExpect(status().isOk())
            .andReturn()
            .getResponse();
    String csv = response.getContentAsString();
    assertThat(response.getContentType()).contains("text/csv");
    assertThat(csv.lines().findFirst().orElseThrow().split(",", -1)).hasSize(20);
    assertThat(csv).contains("\"'=SUM(A1:A2)\"");
    assertThat(audits.findAll())
        .extracting(event -> event.getEventType())
        .contains(AuditEventType.RECONCILIATION_REPORT_EXPORTED);
  }

  private Fixture fixture() {
    User actor =
        users.saveAndFlush(
            new User(
                "report-" + UUID.randomUUID() + "@example.test",
                passwords.encode("Password!2026"),
                Set.of(Role.ANALYST)));
    ImportBatch internal = importedBatch(actor, SourceType.INTERNAL, "canonical-internal");
    ImportBatch external = importedBatch(actor, SourceType.EXTERNAL, "canonical-external");
    MatchingRuleConfig config =
        new MatchingRuleConfig(
            2,
            new BigDecimal("0.5000"),
            new BigDecimal("40.00"),
            new BigDecimal("30.00"),
            new BigDecimal("20.00"),
            new BigDecimal("10.00"),
            new BigDecimal("75.00"));
    MatchingRule rule =
        rules.saveAndFlush(
            new MatchingRule(UUID.randomUUID(), "report-rule-" + UUID.randomUUID(), 1, config));
    MatchingRuleSnapshot snapshot =
        snapshots.saveAndFlush(new MatchingRuleSnapshot(rule, objectMapper.valueToTree(config)));
    ReconciliationJob job =
        jobs.saveAndFlush(
            new ReconciliationJob(internal.getId(), external.getId(), snapshot.getId(), 1));
    Transaction internalTransaction = transaction(internal, "INTERNAL", "=SUM(A1:A2)");
    Transaction externalTransaction = transaction(external, "EXTERNAL", "Safe, description");
    results.saveAndFlush(
        new ReconciliationResult(
            job.getId(),
            internalTransaction.getId(),
            externalTransaction.getId(),
            MatchingResultStatus.MATCHED,
            new BigDecimal("100.00"),
            objectMapper.createObjectNode(),
            BigDecimal.ZERO.setScale(4),
            "c".repeat(64)));
    return new Fixture(actor, job);
  }

  private ImportBatch importedBatch(User owner, SourceType sourceType, String mappingName) {
    ColumnMapping mapping =
        mappings
            .findFirstByNameAndSourceTypeAndEnabledTrueOrderByMappingVersionDesc(
                mappingName, sourceType)
            .orElseThrow();
    ImportBatch batch = new ImportBatch(owner.getId(), sourceType, mapping, 1);
    batch.beginImport(false);
    batch.completeImport();
    return imports.saveAndFlush(batch);
  }

  private Transaction transaction(ImportBatch batch, String externalId, String description) {
    return transactions.saveAndFlush(
        new Transaction(
            batch.getId(),
            batch.getSourceType(),
            externalId,
            LocalDate.of(2026, 8, 6),
            new BigDecimal("10.0000"),
            "USD",
            description,
            "REF-" + externalId,
            "REF-" + externalId,
            UUID.randomUUID().toString().replace("-", "") + "0".repeat(32),
            2,
            TransactionProcessingStatus.IMPORTED));
  }

  private record Fixture(User actor, ReconciliationJob job) {}
}
