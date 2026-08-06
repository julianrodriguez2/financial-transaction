package com.reconforge.reconciliation.api;

import com.reconforge.matching.domain.MatchingResultStatus;
import com.reconforge.reconciliation.application.ResultReviewService;
import com.reconforge.security.CurrentUserProvider;
import jakarta.validation.Valid;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import java.util.List;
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
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/reconciliation-results")
public class ReconciliationResultsController {

  private final ResultReviewService service;
  private final CurrentUserProvider currentUser;

  public ReconciliationResultsController(
      ResultReviewService service, CurrentUserProvider currentUser) {
    this.service = service;
    this.currentUser = currentUser;
  }

  @GetMapping
  public Page<ResultReviewService.ResultSummary> search(
      @RequestParam(required = false) UUID reconciliationJobId,
      @RequestParam(required = false) MatchingResultStatus status,
      @PageableDefault(size = 25) Pageable pageable) {
    return service.search(reconciliationJobId, status, pageable);
  }

  @GetMapping("/{resultId}")
  public ResultReviewService.ResultDetail findOne(@PathVariable UUID resultId) {
    return service.findOne(resultId);
  }

  @PostMapping("/{resultId}/manual-link")
  public ResponseEntity<ResultReviewService.ResultDetail> manualLink(
      @PathVariable UUID resultId, @Valid @RequestBody ManualLinkRequest request) {
    return ResponseEntity.ok(
        service.manualLink(
            resultId,
            request.internalTransactionId(),
            request.externalTransactionId(),
            request.note(),
            request.expectedVersion(),
            currentUser.requireCurrentUser()));
  }

  @PostMapping("/{resultId}/resolve")
  public ResponseEntity<ResultReviewService.ResultDetail> resolve(
      @PathVariable UUID resultId, @Valid @RequestBody ResolveRequest request) {
    return ResponseEntity.ok(
        service.resolve(
            resultId,
            request.note(),
            request.expectedVersion(),
            currentUser.requireCurrentUser()));
  }

  @GetMapping("/{resultId}/history")
  public List<ResultReviewService.HistoryEntry> history(@PathVariable UUID resultId) {
    return service.history(resultId);
  }

  public record ManualLinkRequest(
      @NotNull UUID internalTransactionId,
      @NotNull UUID externalTransactionId,
      @NotBlank @Size(max = 1000) String note,
      @Min(0) long expectedVersion) {}

  public record ResolveRequest(
      @NotBlank @Size(max = 1000) String note, @Min(0) long expectedVersion) {}
}
