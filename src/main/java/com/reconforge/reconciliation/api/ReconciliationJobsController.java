package com.reconforge.reconciliation.api;

import com.reconforge.reconciliation.application.ReconciliationJobService;
import com.reconforge.reconciliation.domain.ReconciliationJob;
import com.reconforge.reconciliation.domain.ReconciliationJobStatus;
import com.reconforge.security.CurrentUserProvider;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotNull;
import java.math.BigDecimal;
import java.time.Instant;
import java.util.UUID;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.web.PageableDefault;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/reconciliation-jobs")
public class ReconciliationJobsController {

  private final ReconciliationJobService service;
  private final CurrentUserProvider currentUser;

  public ReconciliationJobsController(
      ReconciliationJobService service, CurrentUserProvider currentUser) {
    this.service = service;
    this.currentUser = currentUser;
  }

  @PostMapping
  public ResponseEntity<LaunchResponse> create(@Valid @RequestBody CreateRequest request) {
    var launch =
        service.createAndLaunch(
            request.internalImportBatchId(),
            request.externalImportBatchId(),
            request.matchingRuleSnapshotId(),
            request.allowRerun(),
            currentUser.requireCurrentUser());
    return ResponseEntity.accepted()
        .body(
            new LaunchResponse(
                launch.reconciliationJobId(), launch.batchExecutionId(), launch.batchStatus()));
  }

  @GetMapping
  public Page<JobResponse> findAll(@PageableDefault(size = 25) Pageable pageable) {
    return service.findAll(pageable).map(JobResponse::from);
  }

  @GetMapping("/{jobId}")
  public JobResponse findOne(@PathVariable UUID jobId) {
    return JobResponse.from(service.findOne(jobId));
  }

  @PostMapping("/{jobId}/restart")
  public ResponseEntity<LaunchResponse> restart(@PathVariable UUID jobId) {
    var launch = service.restart(jobId, currentUser.requireCurrentUser());
    return ResponseEntity.accepted()
        .body(
            new LaunchResponse(
                launch.reconciliationJobId(), launch.batchExecutionId(), launch.batchStatus()));
  }

  public record CreateRequest(
      @NotNull UUID internalImportBatchId,
      @NotNull UUID externalImportBatchId,
      @NotNull UUID matchingRuleSnapshotId,
      boolean allowRerun) {}

  public record LaunchResponse(
      UUID reconciliationJobId, Long batchExecutionId, String batchStatus) {}

  public record JobResponse(
      UUID id,
      UUID internalImportBatchId,
      UUID externalImportBatchId,
      UUID matchingRuleSnapshotId,
      int rerunNumber,
      ReconciliationJobStatus status,
      long processedResults,
      long totalResults,
      long matchedResults,
      long probableResults,
      long unmatchedInternalResults,
      long unmatchedExternalResults,
      long duplicateResults,
      long invalidResults,
      BigDecimal totalMonetaryDifference,
      Instant createdAt,
      Instant startedAt,
      Instant completedAt) {

    static JobResponse from(ReconciliationJob job) {
      return new JobResponse(
          job.getId(),
          job.getInternalImportBatchId(),
          job.getExternalImportBatchId(),
          job.getMatchingRuleSnapshotId(),
          job.getRerunNumber(),
          job.getStatus(),
          job.getProcessedResults(),
          job.getTotalResults(),
          job.getMatchedResults(),
          job.getProbableResults(),
          job.getUnmatchedInternalResults(),
          job.getUnmatchedExternalResults(),
          job.getDuplicateResults(),
          job.getInvalidResults(),
          job.getTotalMonetaryDifference(),
          job.getCreatedAt(),
          job.getStartedAt(),
          job.getCompletedAt());
    }
  }
}
