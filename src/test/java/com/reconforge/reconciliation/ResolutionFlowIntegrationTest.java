package com.reconforge.reconciliation;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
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
import com.reconforge.reconciliation.domain.ResolutionStatus;
import com.reconforge.reconciliation.infrastructure.ReconciliationJobRepository;
import com.reconforge.reconciliation.infrastructure.ReconciliationResultRepository;
import com.reconforge.reconciliation.infrastructure.ResolutionHistoryRepository;
import com.reconforge.reconciliation.infrastructure.ResolutionRepository;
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
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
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
class ResolutionFlowIntegrationTest {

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
  @Autowired private ResolutionRepository resolutions;
  @Autowired private ResolutionHistoryRepository histories;
  @Autowired private AuditEventRepository audits;
  @Autowired private JdbcTemplate jdbcTemplate;

  @DynamicPropertySource
  static void databaseProperties(DynamicPropertyRegistry registry) {
    registry.add("spring.datasource.url", POSTGRES::getJdbcUrl);
    registry.add("spring.datasource.username", POSTGRES::getUsername);
    registry.add("spring.datasource.password", POSTGRES::getPassword);
    registry.add("reconforge.security.jwt.secret", () -> TEST_JWT_SECRET);
  }

  @Test
  void supportsPaginatedManualLinkResolveHistoryAndAuditFlow() throws Exception {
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
            get("/api/reconciliation-results")
                .param("reconciliationJobId", fixture.job().getId().toString())
                .header("Authorization", authorization))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.content[0].originalClassification").value("UNMATCHED_INTERNAL"));

    mockMvc
        .perform(
            post("/api/reconciliation-results/{id}/manual-link", fixture.result().getId())
                .header("Authorization", authorization)
                .contentType("application/json")
                .content(
                    objectMapper.writeValueAsString(
                        Map.of(
                            "internalTransactionId",
                            fixture.manualInternal().getId(),
                            "externalTransactionId",
                            fixture.manualExternal().getId(),
                            "note",
                            "Linked after analyst review",
                            "expectedVersion",
                            0))))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.result.resolutionStatus").value("MANUALLY_LINKED"));

    mockMvc
        .perform(
            post("/api/reconciliation-results/{id}/resolve", fixture.result().getId())
                .header("Authorization", authorization)
                .contentType("application/json")
                .content(
                    objectMapper.writeValueAsString(
                        Map.of("note", "Confirmed against source evidence", "expectedVersion", 0))))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.result.originalClassification").value("UNMATCHED_INTERNAL"))
        .andExpect(jsonPath("$.result.currentStatus").value("RESOLVED"));

    mockMvc
        .perform(
            get("/api/reconciliation-results/{id}/history", fixture.result().getId())
                .header("Authorization", authorization))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$[0].eventType").value("MANUAL_LINKED"))
        .andExpect(jsonPath("$[1].eventType").value("RESOLVED"));

    assertThat(resolutions.findByReconciliationResultId(fixture.result().getId()))
        .get()
        .extracting(resolution -> resolution.getStatus())
        .isEqualTo(ResolutionStatus.RESOLVED);
    assertThat(
            histories.findAllByReconciliationResultIdOrderByCreatedAtAsc(fixture.result().getId()))
        .hasSize(2);
    assertThat(audits.findAll())
        .extracting(event -> event.getEventType())
        .contains(
            AuditEventType.RECONCILIATION_MANUAL_LINKED,
            AuditEventType.RECONCILIATION_RESULT_RESOLVED);
    UUID historyId =
        histories
            .findAllByReconciliationResultIdOrderByCreatedAtAsc(fixture.result().getId())
            .getFirst()
            .getId();
    assertThatThrownBy(
            () ->
                jdbcTemplate.update(
                    "update resolution_history set note = 'changed' where id = ?", historyId))
        .isInstanceOf(Exception.class);
  }

  private Fixture fixture() {
    User actor =
        users.saveAndFlush(
            new User(
                "review-" + UUID.randomUUID() + "@example.test",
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
            new MatchingRule(UUID.randomUUID(), "review-rule-" + UUID.randomUUID(), 1, config));
    MatchingRuleSnapshot snapshot =
        snapshots.saveAndFlush(new MatchingRuleSnapshot(rule, objectMapper.valueToTree(config)));
    ReconciliationJob job =
        jobs.saveAndFlush(
            new ReconciliationJob(internal.getId(), external.getId(), snapshot.getId(), 1));
    Transaction originalInternal = transaction(internal, "ORIGINAL", 2);
    Transaction manualInternal = transaction(internal, "MANUAL-I", 3);
    Transaction manualExternal = transaction(external, "MANUAL-E", 2);
    ReconciliationResult result =
        results.saveAndFlush(
            new ReconciliationResult(
                job.getId(),
                originalInternal.getId(),
                null,
                MatchingResultStatus.UNMATCHED_INTERNAL,
                BigDecimal.ZERO,
                objectMapper.createObjectNode(),
                null,
                "b".repeat(64)));
    return new Fixture(actor, job, result, manualInternal, manualExternal);
  }

  private ImportBatch importedBatch(User owner, SourceType sourceType, String mappingName) {
    ColumnMapping mapping =
        mappings
            .findFirstByNameAndSourceTypeAndEnabledTrueOrderByMappingVersionDesc(
                mappingName, sourceType)
            .orElseThrow();
    ImportBatch batch = new ImportBatch(owner.getId(), sourceType, mapping, 3);
    batch.beginImport(false);
    batch.completeImport();
    return imports.saveAndFlush(batch);
  }

  private Transaction transaction(ImportBatch batch, String externalId, long rowNumber) {
    return transactions.saveAndFlush(
        new Transaction(
            batch.getId(),
            batch.getSourceType(),
            externalId,
            LocalDate.of(2026, 8, 6),
            new BigDecimal("10.0000"),
            "USD",
            "Synthetic transaction",
            "REF-" + externalId,
            "REF-" + externalId,
            UUID.randomUUID().toString().replace("-", "") + "0".repeat(32),
            rowNumber,
            TransactionProcessingStatus.IMPORTED));
  }

  private record Fixture(
      User actor,
      ReconciliationJob job,
      ReconciliationResult result,
      Transaction manualInternal,
      Transaction manualExternal) {}
}
