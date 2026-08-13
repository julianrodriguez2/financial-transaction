package com.reconforge;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.asyncDispatch;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.multipart;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.request;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.reconforge.audit.infrastructure.AuditEventRepository;
import com.reconforge.importing.domain.SourceType;
import com.reconforge.matching.domain.MatchingResultStatus;
import com.reconforge.reconciliation.infrastructure.ReconciliationJobRepository;
import com.reconforge.reconciliation.infrastructure.ReconciliationResultRepository;
import com.reconforge.security.api.AuthController;
import com.reconforge.support.PostgresTestContainer;
import com.reconforge.transaction.domain.Transaction;
import com.reconforge.transaction.infrastructure.TransactionRepository;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Map;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.core.io.ClassPathResource;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;
import org.testcontainers.containers.PostgreSQLContainer;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;

@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("local")
@Testcontainers
class EndToEndWorkflowIntegrationTest {

  private static final String TEST_JWT_SECRET =
      "cmVjb25mb3JnZS10ZXN0LXNpZ25pbmctc2VjcmV0LW11c3QtYmUtMzItYnl0ZXMtbG9uZw==";
  private static final Path STORAGE_ROOT = createStorageRoot();

  @Container static final PostgreSQLContainer<?> POSTGRES = PostgresTestContainer.create();

  @Autowired private MockMvc mockMvc;
  @Autowired private ObjectMapper objectMapper;
  @Autowired private TransactionRepository transactions;
  @Autowired private ReconciliationJobRepository jobs;
  @Autowired private ReconciliationResultRepository results;
  @Autowired private AuditEventRepository audits;

  @DynamicPropertySource
  static void properties(DynamicPropertyRegistry registry) {
    registry.add("spring.datasource.url", POSTGRES::getJdbcUrl);
    registry.add("spring.datasource.username", POSTGRES::getUsername);
    registry.add("spring.datasource.password", POSTGRES::getPassword);
    registry.add("reconforge.security.jwt.secret", () -> TEST_JWT_SECRET);
    registry.add("reconforge.storage.local.root", STORAGE_ROOT::toString);
    registry.add("reconforge.local-seed.enabled", () -> true);
    registry.add("reconforge.local-seed.admin-password", () -> "AdminPassword!2026");
    registry.add("reconforge.local-seed.analyst-password", () -> "AnalystPassword!2026");
    registry.add("reconforge.import-batch.chunk-size", () -> 1);
    registry.add("reconforge.reconciliation-batch.chunk-size", () -> 1);
  }

  @Test
  void completesTheSyntheticApiWorkflowFromLoginToAuditedExport() throws Exception {
    String adminToken = login("admin@reconforge.local", "AdminPassword!2026");
    String analystToken = login("analyst@reconforge.local", "AnalystPassword!2026");

    UUID internalImport =
        upload(
            "fixtures/e2e/internal.csv", SourceType.INTERNAL, "canonical-internal", analystToken);
    UUID externalImport =
        upload(
            "fixtures/e2e/external.csv", SourceType.EXTERNAL, "canonical-external", analystToken);
    startImport(internalImport, analystToken);
    startImport(externalImport, analystToken);

    mockMvc
        .perform(
            get("/api/imports/{id}/progress", internalImport)
                .header("Authorization", bearer(analystToken)))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.status").value("IMPORTED"))
        .andExpect(jsonPath("$.persistedTransactions").value(2));

    UUID snapshotId = createRule(adminToken);
    UUID reconciliationJob =
        startReconciliation(internalImport, externalImport, snapshotId, analystToken);
    assertThat(jobs.findById(reconciliationJob))
        .get()
        .extracting(job -> job.getStatus().name())
        .isEqualTo("COMPLETED");

    JsonNode unmatchedInternal =
        objectMapper
            .readTree(
                mockMvc
                    .perform(
                        get("/api/reconciliation-results")
                            .param("reconciliationJobId", reconciliationJob.toString())
                            .param("status", MatchingResultStatus.UNMATCHED_INTERNAL.name())
                            .header("Authorization", bearer(analystToken)))
                    .andExpect(status().isOk())
                    .andExpect(
                        jsonPath("$.content[0].originalClassification").value("UNMATCHED_INTERNAL"))
                    .andReturn()
                    .getResponse()
                    .getContentAsString())
            .path("content")
            .get(0);

    UUID resultId = UUID.fromString(unmatchedInternal.path("id").asText());
    long reviewVersion = unmatchedInternal.path("reviewVersion").asLong();
    UUID manualInternal = transaction(internalImport, "MANUAL-I").getId();
    UUID manualExternal = transaction(externalImport, "MANUAL-E").getId();

    mockMvc
        .perform(
            post("/api/reconciliation-results/{id}/manual-link", resultId)
                .header("Authorization", bearer(analystToken))
                .contentType("application/json")
                .content(
                    objectMapper.writeValueAsString(
                        Map.of(
                            "internalTransactionId", manualInternal,
                            "externalTransactionId", manualExternal,
                            "note", "Synthetic analyst link",
                            "expectedVersion", reviewVersion))))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.result.resolutionStatus").value("MANUALLY_LINKED"));

    mockMvc
        .perform(
            post("/api/reconciliation-results/{id}/resolve", resultId)
                .header("Authorization", bearer(analystToken))
                .contentType("application/json")
                .content(
                    objectMapper.writeValueAsString(
                        Map.of(
                            "note",
                            "Synthetic review completed",
                            "expectedVersion",
                            reviewVersion))))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.result.currentStatus").value("RESOLVED"));

    mockMvc
        .perform(
            get("/api/reports/reconciliation/{id}/summary", reconciliationJob)
                .header("Authorization", bearer(analystToken)))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.totalResults").value(3))
        .andExpect(jsonPath("$.resolvedResults").value(1));
    MvcResult exportResult =
        mockMvc
            .perform(
                get("/api/reports/reconciliation/{id}/export", reconciliationJob)
                    .header("Authorization", bearer(analystToken)))
            .andExpect(request().asyncStarted())
            .andReturn();
    String csv =
        mockMvc
            .perform(asyncDispatch(exportResult))
            .andExpect(status().isOk())
            .andReturn()
            .getResponse()
            .getContentAsString();
    assertThat(csv.lines().findFirst().orElseThrow().split(",", -1)).hasSize(20);

    mockMvc
        .perform(get("/api/audit-events?size=100").header("Authorization", bearer(adminToken)))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.content").isArray());
    assertThat(audits.findAll().stream().map(event -> event.getEventType().name()))
        .contains(
            "LOGIN_SUCCEEDED",
            "IMPORT_UPLOAD_SUCCEEDED",
            "IMPORT_BATCH_COMPLETED",
            "RECONCILIATION_COMPLETED",
            "RECONCILIATION_MANUAL_LINKED",
            "RECONCILIATION_RESULT_RESOLVED",
            "RECONCILIATION_REPORT_EXPORTED");
    assertThat(results.countByReconciliationJobId(reconciliationJob)).isEqualTo(3);
  }

  private String login(String email, String password) throws Exception {
    String response =
        mockMvc
            .perform(
                post("/api/auth/login")
                    .contentType("application/json")
                    .content(
                        objectMapper.writeValueAsString(
                            new AuthController.LoginRequest(email, password))))
            .andExpect(status().isOk())
            .andReturn()
            .getResponse()
            .getContentAsString();
    return objectMapper.readTree(response).path("accessToken").asText();
  }

  private UUID upload(String fixture, SourceType sourceType, String mapping, String token)
      throws Exception {
    MockMultipartFile file =
        new MockMultipartFile(
            "file", "synthetic.csv", "text/csv", new ClassPathResource(fixture).getInputStream());
    String response =
        mockMvc
            .perform(
                multipart("/api/imports")
                    .file(file)
                    .param("sourceType", sourceType.name())
                    .param("mapping", mapping)
                    .header("Authorization", bearer(token)))
            .andExpect(status().isCreated())
            .andReturn()
            .getResponse()
            .getContentAsString();
    return UUID.fromString(objectMapper.readTree(response).path("id").asText());
  }

  private void startImport(UUID importId, String token) throws Exception {
    mockMvc
        .perform(post("/api/imports/{id}/start", importId).header("Authorization", bearer(token)))
        .andExpect(status().isAccepted());
  }

  private UUID createRule(String token) throws Exception {
    String response =
        mockMvc
            .perform(
                post("/api/matching-rules")
                    .header("Authorization", bearer(token))
                    .contentType("application/json")
                    .content(
                        objectMapper.writeValueAsString(
                            Map.of(
                                "name", "synthetic-e2e-rule",
                                "dateToleranceDays", 1,
                                "amountTolerance", "0.0000",
                                "idWeight", "40.00",
                                "referenceWeight", "30.00",
                                "amountWeight", "20.00",
                                "dateWeight", "10.00",
                                "probableThreshold", "75.00"))))
            .andExpect(status().isCreated())
            .andExpect(jsonPath("$.matchingRuleSnapshotId").isNotEmpty())
            .andReturn()
            .getResponse()
            .getContentAsString();
    return UUID.fromString(objectMapper.readTree(response).path("matchingRuleSnapshotId").asText());
  }

  private UUID startReconciliation(UUID internalId, UUID externalId, UUID snapshotId, String token)
      throws Exception {
    String response =
        mockMvc
            .perform(
                post("/api/reconciliation-jobs")
                    .header("Authorization", bearer(token))
                    .contentType("application/json")
                    .content(
                        objectMapper.writeValueAsString(
                            Map.of(
                                "internalImportBatchId", internalId,
                                "externalImportBatchId", externalId,
                                "matchingRuleSnapshotId", snapshotId,
                                "allowRerun", false))))
            .andExpect(status().isAccepted())
            .andReturn()
            .getResponse()
            .getContentAsString();
    return UUID.fromString(objectMapper.readTree(response).path("reconciliationJobId").asText());
  }

  private Transaction transaction(UUID importId, String externalTransactionId) {
    return transactions.findAllByImportBatchIdOrderByIdAsc(importId).stream()
        .filter(transaction -> externalTransactionId.equals(transaction.getExternalTransactionId()))
        .findFirst()
        .orElseThrow();
  }

  private String bearer(String token) {
    return "Bearer " + token;
  }

  private static Path createStorageRoot() {
    try {
      return Files.createTempDirectory("reconforge-e2e-storage-");
    } catch (IOException exception) {
      throw new IllegalStateException("Could not create E2E test storage.", exception);
    }
  }
}
