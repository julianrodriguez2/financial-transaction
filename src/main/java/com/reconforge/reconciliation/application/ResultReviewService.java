package com.reconforge.reconciliation.application;

import com.reconforge.audit.application.AuditService;
import com.reconforge.audit.domain.AuditEventType;
import com.reconforge.importing.domain.SourceType;
import com.reconforge.matching.domain.MatchingResultStatus;
import com.reconforge.reconciliation.domain.ReconciliationJob;
import com.reconforge.reconciliation.domain.ReconciliationResult;
import com.reconforge.reconciliation.domain.Resolution;
import com.reconforge.reconciliation.domain.ResolutionEventType;
import com.reconforge.reconciliation.domain.ResolutionHistory;
import com.reconforge.reconciliation.domain.ResolutionStatus;
import com.reconforge.reconciliation.infrastructure.ReconciliationJobRepository;
import com.reconforge.reconciliation.infrastructure.ReconciliationResultRepository;
import com.reconforge.reconciliation.infrastructure.ResolutionHistoryRepository;
import com.reconforge.reconciliation.infrastructure.ResolutionRepository;
import com.reconforge.security.CurrentUser;
import com.reconforge.transaction.domain.Transaction;
import com.reconforge.transaction.domain.TransactionProcessingStatus;
import com.reconforge.transaction.infrastructure.TransactionRepository;
import java.util.Map;
import java.util.Objects;
import java.util.UUID;
import java.util.function.Function;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.domain.Specification;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class ResultReviewService {

  private final ReconciliationResultRepository results;
  private final ReconciliationJobRepository jobs;
  private final ResolutionRepository resolutions;
  private final ResolutionHistoryRepository histories;
  private final TransactionRepository transactions;
  private final AuditService audit;

  public ResultReviewService(
      ReconciliationResultRepository results,
      ReconciliationJobRepository jobs,
      ResolutionRepository resolutions,
      ResolutionHistoryRepository histories,
      TransactionRepository transactions,
      AuditService audit) {
    this.results = results;
    this.jobs = jobs;
    this.resolutions = resolutions;
    this.histories = histories;
    this.transactions = transactions;
    this.audit = audit;
  }

  @PreAuthorize("hasAnyRole('ADMIN', 'ANALYST')")
  @Transactional(readOnly = true)
  public Page<ResultSummary> search(
      UUID reconciliationJobId, MatchingResultStatus originalStatus, Pageable pageable) {
    Specification<ReconciliationResult> specification = Specification.where(null);
    if (reconciliationJobId != null) {
      specification =
          specification.and(
              (root, query, builder) ->
                  builder.equal(root.get("reconciliationJobId"), reconciliationJobId));
    }
    if (originalStatus != null) {
      specification =
          specification.and(
              (root, query, builder) -> builder.equal(root.get("status"), originalStatus));
    }
    Page<ReconciliationResult> page = results.findAll(specification, pageable);
    Map<UUID, Resolution> resolutionByResultId =
        resolutions
            .findAllByReconciliationResultIdIn(page.map(ReconciliationResult::getId).toList())
            .stream()
            .collect(
                java.util.stream.Collectors.toMap(
                    Resolution::getReconciliationResultId, Function.identity()));
    return page.map(result -> ResultSummary.from(result, resolutionByResultId.get(result.getId())));
  }

  @PreAuthorize("hasAnyRole('ADMIN', 'ANALYST')")
  @Transactional(readOnly = true)
  public ResultDetail findOne(UUID id) {
    ReconciliationResult result = getResult(id);
    Resolution resolution = resolutions.findByReconciliationResultId(id).orElse(null);
    return detail(result, resolution);
  }

  @PreAuthorize("hasAnyRole('ADMIN', 'ANALYST')")
  @Transactional
  public ResultDetail manualLink(
      UUID resultId,
      UUID internalTransactionId,
      UUID externalTransactionId,
      String note,
      long expectedVersion,
      CurrentUser actor) {
    ReconciliationResult result = getResult(resultId);
    assertReviewable(result);
    if (expectedVersion != 0
        || resolutions.findByReconciliationResultIdForUpdate(resultId).isPresent()) {
      throw new ResolutionStateException(
          "This result has already been reviewed; refresh and try again.");
    }

    ReconciliationJob job =
        jobs.findById(result.getReconciliationJobId())
            .orElseThrow(
                () -> new ResolutionStateException("The reconciliation job no longer exists."));
    Transaction internal =
        validateTransaction(
            internalTransactionId, job.getInternalImportBatchId(), SourceType.INTERNAL);
    Transaction external =
        validateTransaction(
            externalTransactionId, job.getExternalImportBatchId(), SourceType.EXTERNAL);
    if (!internal.getCurrency().equals(external.getCurrency())) {
      throw new ResolutionStateException(
          "Manual links must use transactions in the same currency.");
    }

    Resolution resolution =
        Resolution.manualLink(
            resultId,
            job.getId(),
            internalTransactionId,
            externalTransactionId,
            normalizedNote(note));
    try {
      resolution = resolutions.saveAndFlush(resolution);
    } catch (DataIntegrityViolationException exception) {
      throw new ResolutionStateException(
          "One of the selected transactions is already manually linked in this reconciliation run.");
    }
    histories.save(
        new ResolutionHistory(
            resolution.getId(),
            resultId,
            ResolutionEventType.MANUAL_LINKED,
            resolution.getStatus(),
            actor.id(),
            resolution.getResolutionNote(),
            resolution.getVersion()));
    audit.record(
        AuditEventType.RECONCILIATION_MANUAL_LINKED,
        actor.id(),
        "RECONCILIATION_RESULT",
        resultId,
        Map.of("reconciliationJobId", job.getId()));
    return detail(result, resolution);
  }

  @PreAuthorize("hasAnyRole('ADMIN', 'ANALYST')")
  @Transactional
  public ResultDetail resolve(UUID resultId, String note, long expectedVersion, CurrentUser actor) {
    ReconciliationResult result = getResult(resultId);
    assertReviewable(result);
    Resolution resolution =
        resolutions.findByReconciliationResultIdForUpdate(resultId).orElse(null);
    if (resolution == null) {
      if (expectedVersion != 0) {
        throw new ResolutionStateException("This result changed; refresh and try again.");
      }
      resolution =
          Resolution.resolve(resultId, result.getReconciliationJobId(), normalizedNote(note));
    } else {
      assertExpectedVersion(resolution, expectedVersion);
      if (resolution.getStatus() != ResolutionStatus.MANUALLY_LINKED) {
        throw new ResolutionStateException("A resolved result cannot be resolved again.");
      }
      resolution.resolve(normalizedNote(note));
    }
    try {
      resolution = resolutions.saveAndFlush(resolution);
    } catch (DataIntegrityViolationException exception) {
      throw new ResolutionStateException("This result changed; refresh and try again.");
    }
    histories.save(
        new ResolutionHistory(
            resolution.getId(),
            resultId,
            ResolutionEventType.RESOLVED,
            ResolutionStatus.RESOLVED,
            actor.id(),
            resolution.getResolutionNote(),
            resolution.getVersion()));
    audit.record(
        AuditEventType.RECONCILIATION_RESULT_RESOLVED,
        actor.id(),
        "RECONCILIATION_RESULT",
        resultId,
        Map.of("reconciliationJobId", result.getReconciliationJobId()));
    return detail(result, resolution);
  }

  @PreAuthorize("hasAnyRole('ADMIN', 'ANALYST')")
  @Transactional(readOnly = true)
  public java.util.List<HistoryEntry> history(UUID resultId) {
    getResult(resultId);
    return histories.findAllByReconciliationResultIdOrderByCreatedAtAsc(resultId).stream()
        .map(HistoryEntry::from)
        .toList();
  }

  private ReconciliationResult getResult(UUID id) {
    return results.findById(id).orElseThrow(() -> new ReconciliationResultNotFoundException(id));
  }

  private Transaction validateTransaction(
      UUID id, UUID expectedImportBatchId, SourceType expectedSource) {
    Transaction transaction =
        transactions
            .findById(id)
            .orElseThrow(
                () -> new ResolutionStateException("Selected transaction does not exist."));
    if (transaction.getSourceType() != expectedSource
        || !transaction.getImportBatchId().equals(expectedImportBatchId)
        || transaction.getProcessingStatus() != TransactionProcessingStatus.IMPORTED) {
      throw new ResolutionStateException(
          "Selected transaction is not valid for this reconciliation side.");
    }
    return transaction;
  }

  private void assertReviewable(ReconciliationResult result) {
    if (result.getStatus() == MatchingResultStatus.MATCHED
        || result.getStatus() == MatchingResultStatus.INVALID
        || result.getStatus() == MatchingResultStatus.RESOLVED) {
      throw new ResolutionStateException(
          "Only non-invalid reconciliation exceptions can be reviewed.");
    }
  }

  private void assertExpectedVersion(Resolution resolution, long expectedVersion) {
    if (resolution.getVersion() != expectedVersion) {
      throw new ResolutionStateException("This result changed; refresh and try again.");
    }
  }

  private String normalizedNote(String note) {
    String normalized = Objects.requireNonNull(note, "note").trim();
    if (normalized.isEmpty() || normalized.length() > 1000) {
      throw new IllegalArgumentException("Resolution note must contain 1 to 1000 characters.");
    }
    return normalized;
  }

  private ResultDetail detail(ReconciliationResult result, Resolution resolution) {
    UUID internalId =
        resolution != null && resolution.getManualInternalTransactionId() != null
            ? resolution.getManualInternalTransactionId()
            : result.getInternalTransactionId();
    UUID externalId =
        resolution != null && resolution.getManualExternalTransactionId() != null
            ? resolution.getManualExternalTransactionId()
            : result.getExternalTransactionId();
    return new ResultDetail(
        ResultSummary.from(result, resolution),
        side(internalId),
        side(externalId),
        result.getExplanation());
  }

  private TransactionSide side(UUID transactionId) {
    if (transactionId == null) {
      return null;
    }
    Transaction transaction =
        transactions
            .findById(transactionId)
            .orElseThrow(() -> new ResolutionStateException("Result transaction is missing."));
    return TransactionSide.from(transaction);
  }

  public record ResultSummary(
      UUID id,
      UUID reconciliationJobId,
      MatchingResultStatus originalClassification,
      MatchingResultStatus currentStatus,
      java.math.BigDecimal confidenceScore,
      java.math.BigDecimal amountDifference,
      long reviewVersion,
      ResolutionStatus resolutionStatus,
      java.time.Instant createdAt) {

    static ResultSummary from(ReconciliationResult result, Resolution resolution) {
      return new ResultSummary(
          result.getId(),
          result.getReconciliationJobId(),
          result.getStatus(),
          resolution != null && resolution.getStatus() == ResolutionStatus.RESOLVED
              ? MatchingResultStatus.RESOLVED
              : result.getStatus(),
          result.getConfidenceScore(),
          result.getAmountDifference(),
          resolution == null ? 0 : resolution.getVersion(),
          resolution == null ? null : resolution.getStatus(),
          result.getCreatedAt());
    }
  }

  public record ResultDetail(
      ResultSummary result,
      TransactionSide internalTransaction,
      TransactionSide externalTransaction,
      com.fasterxml.jackson.databind.JsonNode explanation) {}

  public record TransactionSide(
      UUID id,
      String externalTransactionId,
      java.time.LocalDate transactionDate,
      java.math.BigDecimal amount,
      String currency,
      String description,
      String reference) {

    static TransactionSide from(Transaction transaction) {
      return new TransactionSide(
          transaction.getId(),
          transaction.getExternalTransactionId(),
          transaction.getTransactionDate(),
          transaction.getAmount(),
          transaction.getCurrency(),
          transaction.getDescription(),
          transaction.getReference());
    }
  }

  public record HistoryEntry(
      UUID id,
      ResolutionEventType eventType,
      ResolutionStatus status,
      UUID actorId,
      String note,
      long resolutionVersion,
      java.time.Instant createdAt) {

    static HistoryEntry from(ResolutionHistory history) {
      return new HistoryEntry(
          history.getId(),
          history.getEventType(),
          history.getStatus(),
          history.getActorId(),
          history.getNote(),
          history.getResolutionVersion(),
          history.getCreatedAt());
    }
  }
}
