package com.reconforge.reporting.api;

import com.reconforge.reporting.application.ReconciliationReportService;
import com.reconforge.security.CurrentUserProvider;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import io.swagger.v3.oas.annotations.security.SecurityRequirement;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.util.UUID;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.servlet.mvc.method.annotation.StreamingResponseBody;

@RestController
@RequestMapping("/api/reports/reconciliation")
@SecurityRequirement(name = "bearerAuth")
public class ReconciliationReportsController {

  private final ReconciliationReportService service;
  private final CurrentUserProvider currentUser;

  public ReconciliationReportsController(
      ReconciliationReportService service, CurrentUserProvider currentUser) {
    this.service = service;
    this.currentUser = currentUser;
  }

  @Operation(
      summary = "Get reconciliation summary",
      description = "Returns current result classification totals for one reconciliation run.")
  @ApiResponse(responseCode = "200", description = "Summary returned")
  @GetMapping("/{jobId}/summary")
  public ReconciliationReportService.ReconciliationSummary summary(@PathVariable UUID jobId) {
    return service.summary(jobId);
  }

  @Operation(
      summary = "Export reconciliation CSV",
      description = "Streams RFC 4180 CSV for one reconciliation run with formula-safe cells.")
  @ApiResponse(responseCode = "200", description = "CSV stream returned")
  @GetMapping(value = "/{jobId}/export", produces = "text/csv")
  public ResponseEntity<StreamingResponseBody> export(@PathVariable UUID jobId) {
    service.auditExport(jobId, currentUser.requireCurrentUser());
    StreamingResponseBody body =
        outputStream -> {
          try (var writer = new java.io.OutputStreamWriter(outputStream, StandardCharsets.UTF_8)) {
            service.writeCsv(jobId, writer);
          } catch (IOException exception) {
            throw new IllegalStateException(
                "The reconciliation CSV could not be generated.", exception);
          }
        };
    return ResponseEntity.ok()
        .contentType(new MediaType("text", "csv", StandardCharsets.UTF_8))
        .header(
            HttpHeaders.CONTENT_DISPOSITION,
            "attachment; filename=\"reconciliation-" + jobId + ".csv\"")
        .body(body);
  }
}
