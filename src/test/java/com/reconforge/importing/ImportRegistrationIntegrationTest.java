package com.reconforge.importing;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.multipart;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.reconforge.audit.infrastructure.AuditEventRepository;
import com.reconforge.importing.domain.SourceType;
import com.reconforge.importing.infrastructure.ImportBatchRepository;
import com.reconforge.importing.infrastructure.ImportedFileRepository;
import com.reconforge.security.CurrentUser;
import com.reconforge.security.JwtService;
import com.reconforge.support.PostgresTestContainer;
import com.reconforge.user.domain.Role;
import com.reconforge.user.domain.User;
import com.reconforge.user.infrastructure.UserRepository;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.system.CapturedOutput;
import org.springframework.boot.test.system.OutputCaptureExtension;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.web.multipart.MultipartFile;
import org.springframework.mock.web.MockMultipartFile;
import org.testcontainers.containers.PostgreSQLContainer;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;

@SpringBootTest
@AutoConfigureMockMvc
@Testcontainers
@ExtendWith(OutputCaptureExtension.class)
class ImportRegistrationIntegrationTest {

  private static final String TEST_JWT_SECRET =
      "cmVjb25mb3JnZS10ZXN0LXNpZ25pbmctc2VjcmV0LW11c3QtYmUtMzItYnl0ZXMtbG9uZw==";
  private static final Path STORAGE_ROOT = createStorageRoot();

  @Container static final PostgreSQLContainer<?> POSTGRES = PostgresTestContainer.create();

  @Autowired private MockMvc mockMvc;
  @Autowired private UserRepository userRepository;
  @Autowired private ImportBatchRepository importBatchRepository;
  @Autowired private ImportedFileRepository importedFileRepository;
  @Autowired private AuditEventRepository auditEventRepository;
  @Autowired private JwtService jwtService;
  @Autowired private PasswordEncoder passwordEncoder;
  @Autowired private JdbcTemplate jdbcTemplate;

  @DynamicPropertySource
  static void properties(DynamicPropertyRegistry registry) {
    registry.add("spring.datasource.url", POSTGRES::getJdbcUrl);
    registry.add("spring.datasource.username", POSTGRES::getUsername);
    registry.add("spring.datasource.password", POSTGRES::getPassword);
    registry.add("reconforge.security.jwt.secret", () -> TEST_JWT_SECRET);
    registry.add("reconforge.storage.local.root", STORAGE_ROOT::toString);
  }

  @Test
  void requiresAuthenticationForImportEndpoints() throws Exception {
    mockMvc.perform(get("/api/imports")).andExpect(status().isUnauthorized());
  }

  @Test
  void analystCanRegisterAndReadStagedImportMetadata() throws Exception {
    User analyst = createUser(Role.ANALYST);
    String uniqueValue = "analyst-" + UUID.randomUUID();

    var result =
        mockMvc
            .perform(upload(csv(uniqueValue), SourceType.INTERNAL, "canonical-internal", analyst))
            .andExpect(status().isCreated())
            .andExpect(jsonPath("$.sourceType").value("INTERNAL"))
            .andExpect(jsonPath("$.mappingName").value("canonical-internal"))
            .andExpect(jsonPath("$.file.rowCount").value(1))
            .andExpect(jsonPath("$.file.storageKey").doesNotExist())
            .andReturn();

    UUID importId =
        UUID.fromString(
            com.fasterxml.jackson.databind.json.JsonMapper.builder()
                .build()
                .readTree(result.getResponse().getContentAsString())
                .path("id")
                .asText());
    assertThat(importBatchRepository.findById(importId)).isPresent();
    assertThat(importedFileRepository.findByImportBatchId(importId)).isPresent();
    try (var storedFiles = Files.list(STORAGE_ROOT.resolve("imports"))) {
      assertThat(storedFiles.findAny()).isPresent();
    }

    mockMvc
        .perform(get("/api/imports/{id}", importId).header("Authorization", bearerToken(analyst)))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.file.displayName").value("transactions.csv"));
  }

  @Test
  void rejectsUnsafeAndOversizedUploadsWithoutPersistingContent() throws Exception {
    User admin = createUser(Role.ADMIN);

    MockMultipartFile unsafeFilename =
        new MockMultipartFile(
            "file",
            "../transactions.csv",
            "text/csv",
            csvContent("unsafe-" + UUID.randomUUID()).getBytes(StandardCharsets.UTF_8));
    mockMvc
        .perform(upload(unsafeFilename, SourceType.INTERNAL, "canonical-internal", admin))
        .andExpect(status().isBadRequest())
        .andExpect(jsonPath("$.code").value("UNSAFE_FILENAME"));

    byte[] oversized = new byte[5 * 1024 * 1024 + 1];
    java.util.Arrays.fill(oversized, (byte) 'a');
    MockMultipartFile file = new MockMultipartFile("file", "transactions.csv", "text/csv", oversized);
    mockMvc
        .perform(upload(file, SourceType.INTERNAL, "canonical-internal", admin))
        .andExpect(status().isPayloadTooLarge())
        .andExpect(jsonPath("$.code").value("UPLOAD_TOO_LARGE"));
  }

  @Test
  void rejectsCsvThatDoesNotMeetTheSelectedMapping() throws Exception {
    User analyst = createUser(Role.ANALYST);
    MockMultipartFile incompleteCsv =
        new MockMultipartFile(
            "file",
            "transactions.csv",
            "text/csv",
            "id,amount\nexample,10.00\n".getBytes(StandardCharsets.UTF_8));

    mockMvc
        .perform(upload(incompleteCsv, SourceType.INTERNAL, "canonical-internal", analyst))
        .andExpect(status().isBadRequest())
        .andExpect(jsonPath("$.code").value("MAPPING_HEADERS_MISSING"));
  }

  @Test
  void returnsConflictForDuplicateContentAndNeverStoresCsvContentInMetadata(CapturedOutput output)
      throws Exception {
    User admin = createUser(Role.ADMIN);
    String sensitiveCell = "do-not-log-csv-content-" + UUID.randomUUID();
    MockMultipartFile first = csv(sensitiveCell);

    mockMvc
        .perform(upload(first, SourceType.EXTERNAL, "canonical-external", admin))
        .andExpect(status().isCreated());
    mockMvc
        .perform(upload(csv(sensitiveCell), SourceType.EXTERNAL, "canonical-external", admin))
        .andExpect(status().isConflict())
        .andExpect(jsonPath("$.existingImportId").isNotEmpty())
        .andExpect(jsonPath("$.sourceType").value("EXTERNAL"));

    assertThat(auditEventRepository.findAll().stream().map(event -> event.getMetadata().toString()).toList().toString())
        .doesNotContain(sensitiveCell);
    assertThat(output).doesNotContain(sensitiveCell);
    assertThat(
            jdbcTemplate.queryForList(
                "select column_name from information_schema.columns where table_name = 'imported_files'"))
        .allSatisfy(column -> assertThat(column.get("column_name")).isNotEqualTo("content"));
  }

  @Test
  void concurrentDuplicateUploadsProduceOneCreatedImportAndOneConflict() throws Exception {
    User analyst = createUser(Role.ANALYST);
    String value = "race-" + UUID.randomUUID();
    try (ExecutorService executor = Executors.newFixedThreadPool(2)) {
      List<Future<Integer>> results =
          executor.invokeAll(
              List.of(
                  () -> performUploadStatus(csv(value), SourceType.INTERNAL, "canonical-internal", analyst),
                  () -> performUploadStatus(csv(value), SourceType.INTERNAL, "canonical-internal", analyst)));

      assertThat(results.stream().map(this::statusOf).toList()).containsExactlyInAnyOrder(201, 409);
    }
  }

  private int performUploadStatus(
      MultipartFile file, SourceType sourceType, String mapping, User user) throws Exception {
    return mockMvc.perform(upload(file, sourceType, mapping, user)).andReturn().getResponse().getStatus();
  }

  private int statusOf(Future<Integer> result) {
    try {
      return result.get();
    } catch (Exception exception) {
      throw new AssertionError(exception);
    }
  }

  private org.springframework.test.web.servlet.request.MockMultipartHttpServletRequestBuilder upload(
      MultipartFile file, SourceType sourceType, String mapping, User user) {
    MockMultipartFile mockFile =
        file instanceof MockMultipartFile existing
            ? existing
            : new MockMultipartFile(
                "file", file.getOriginalFilename(), file.getContentType(), new byte[0]);
    return multipart("/api/imports")
        .file(mockFile)
        .param("sourceType", sourceType.name())
        .param("mapping", mapping)
        .header("Authorization", bearerToken(user));
  }

  private MockMultipartFile csv(String value) {
    return new MockMultipartFile(
        "file", "transactions.csv", "text/csv", csvContent(value).getBytes(StandardCharsets.UTF_8));
  }

  private String csvContent(String value) {
    return "externalTransactionId,transactionDate,amount,currency,description,reference\n"
        + value
        + ",2026-08-05,10.00,USD,synthetic,ref-1\n";
  }

  private User createUser(Role role) {
    String email = role.name().toLowerCase() + "-" + UUID.randomUUID() + "@example.test";
    return userRepository.saveAndFlush(new User(email, passwordEncoder.encode("Password!2026"), Set.of(role)));
  }

  private String bearerToken(User user) {
    return "Bearer " + jwtService.issueToken(new CurrentUser(user.getId(), user.getEmail(), user.getRoles()));
  }

  private static Path createStorageRoot() {
    try {
      return Files.createTempDirectory("reconforge-import-test-");
    } catch (java.io.IOException exception) {
      throw new IllegalStateException("Unable to create temporary storage root.", exception);
    }
  }
}
