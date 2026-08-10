package com.reconforge.reporting.application;

import com.reconforge.audit.application.AuditService;
import com.reconforge.audit.domain.AuditEventType;
import com.reconforge.matching.domain.MatchingResultStatus;
import com.reconforge.reconciliation.application.ReconciliationNotFoundException;
import com.reconforge.reconciliation.domain.ReconciliationResult;
import com.reconforge.reconciliation.domain.Resolution;
import com.reconforge.reconciliation.domain.ResolutionStatus;
import com.reconforge.reconciliation.infrastructure.ReconciliationJobRepository;
import com.reconforge.reconciliation.infrastructure.ReconciliationResultRepository;
import com.reconforge.reconciliation.infrastructure.ResolutionRepository;
import com.reconforge.security.CurrentUser;
import com.reconforge.transaction.domain.Transaction;
import com.reconforge.transaction.infrastructure.TransactionRepository;
import java.io.IOException;
import java.io.Writer;
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.Collection;
import java.util.EnumMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.function.Function;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Sort;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class ReconciliationReportService {

  private static final int EXPORT_PAGE_SIZE = 500;

  private final ReconciliationJobRepository jobs;
  private final ReconciliationResultRepository results;
  private final ResolutionRepository resolutions;
  private final TransactionRepository transactions;
  private final CsvReportWriter csv;
  private final AuditService audit;

  public ReconciliationReportService(
      ReconciliationJobRepository jobs,
      ReconciliationResultRepository results,
      ResolutionRepository resolutions,
      TransactionRepository transactions,
      CsvReportWriter csv,
      AuditService audit) {
    this.jobs = jobs;
    this.results = results;
    this.resolutions = resolutions;
    this.transactions = transactions;
    this.csv = csv;
    this.audit = audit;
  }

  @PreAuthorize("hasAnyRole('ADMIN', 'ANALYST')")
  @Transactional(readOnly = true)
  public ReconciliationSummary summary(UUID jobId) {
    requireJob(jobId);
    return calculate(results.findAllByReconciliationJobId(jobId));
  }

  @PreAuthorize("hasAnyRole('ADMIN', 'ANALYST')")
  public void auditExport(UUID jobId, CurrentUser actor) {
    requireJob(jobId);
    audit.record(
        AuditEventType.RECONCILIATION_REPORT_EXPORTED,
        actor.id(),
        "RECONCILIATION_JOB",
        jobId,
        Map.of("format", "CSV"));
  }

  @Transactional(readOnly = true)
  public void writeCsv(UUID jobId, Writer writer) throws IOException {
    requireJob(jobId);
    csv.writeRow(writer, CsvRow.headers());
    int pageNumber = 0;
    Page<ReconciliationResult> page;
    do {
      page =
          results.findAll(
              (root, query, builder) -> builder.equal(root.get("reconciliationJobId"), jobId),
              PageRequest.of(
                  pageNumber++,
                  EXPORT_PAGE_SIZE,
                  Sort.by(Sort.Order.asc("createdAt"), Sort.Order.asc("id"))));
      Map<UUID, Resolution> resolutionsByResult =
          resolutions(page.map(ReconciliationResult::getId).toList());
      Map<UUID, Transaction> transactionsById =
          transactions(page.getContent(), resolutionsByResult);
      for (ReconciliationResult result : page) {
        Resolution resolution = resolutionsByResult.get(result.getId());
        csv.writeRow(writer, CsvRow.from(result, resolution, transactionsById).values());
      }
    } while (page.hasNext());
    writer.flush();
  }

  ReconciliationSummary calculate(List<ReconciliationResult> rows) {
    Map<UUID, Resolution> resolutionsByResult =
        resolutions(rows.stream().map(ReconciliationResult::getId).toList());
    EnumMap<MatchingResultStatus, Long> counts = new EnumMap<>(MatchingResultStatus.class);
    for (MatchingResultStatus status : MatchingResultStatus.values()) {
      counts.put(status, 0L);
    }
    BigDecimal totalDifference = BigDecimal.ZERO.setScale(4);
    for (ReconciliationResult row : rows) {
      MatchingResultStatus currentStatus = currentStatus(row, resolutionsByResult.get(row.getId()));
      counts.compute(currentStatus, (ignored, count) -> count + 1);
      if (row.getAmountDifference() != null) {
        totalDifference = totalDifference.add(row.getAmountDifference());
      }
    }
    long total = rows.size();
    BigDecimal matchPercentage =
        total == 0
            ? BigDecimal.ZERO.setScale(2)
            : BigDecimal.valueOf(counts.get(MatchingResultStatus.MATCHED))
                .multiply(BigDecimal.valueOf(100))
                .divide(BigDecimal.valueOf(total), 2, RoundingMode.HALF_UP);
    return new ReconciliationSummary(
        total,
        counts.get(MatchingResultStatus.MATCHED),
        counts.get(MatchingResultStatus.PROBABLE_MATCH),
        counts.get(MatchingResultStatus.UNMATCHED_INTERNAL),
        counts.get(MatchingResultStatus.UNMATCHED_EXTERNAL),
        counts.get(MatchingResultStatus.DUPLICATE),
        counts.get(MatchingResultStatus.INVALID),
        counts.get(MatchingResultStatus.RESOLVED),
        totalDifference.setScale(4),
        matchPercentage);
  }

  private void requireJob(UUID jobId) {
    if (!jobs.existsById(jobId)) {
      throw new ReconciliationNotFoundException(jobId);
    }
  }

  private Map<UUID, Resolution> resolutions(Collection<UUID> resultIds) {
    if (resultIds.isEmpty()) {
      return Map.of();
    }
    return resolutions.findAllByReconciliationResultIdIn(resultIds).stream()
        .collect(
            java.util.stream.Collectors.toMap(
                Resolution::getReconciliationResultId, Function.identity()));
  }

  private Map<UUID, Transaction> transactions(
      List<ReconciliationResult> rows, Map<UUID, Resolution> resolutionsByResult) {
    List<UUID> ids =
        rows.stream()
            .flatMap(
                row -> {
                  Resolution resolution = resolutionsByResult.get(row.getId());
                  UUID internal =
                      resolution != null && resolution.getManualInternalTransactionId() != null
                          ? resolution.getManualInternalTransactionId()
                          : row.getInternalTransactionId();
                  UUID external =
                      resolution != null && resolution.getManualExternalTransactionId() != null
                          ? resolution.getManualExternalTransactionId()
                          : row.getExternalTransactionId();
                  return java.util.stream.Stream.of(internal, external);
                })
            .filter(java.util.Objects::nonNull)
            .distinct()
            .toList();
    return transactions.findAllById(ids).stream()
        .collect(java.util.stream.Collectors.toMap(Transaction::getId, Function.identity()));
  }

  private static MatchingResultStatus currentStatus(
      ReconciliationResult result, Resolution resolution) {
    return resolution != null && resolution.getStatus() == ResolutionStatus.RESOLVED
        ? MatchingResultStatus.RESOLVED
        : result.getStatus();
  }

  public record ReconciliationSummary(
      long totalResults,
      long matchedResults,
      long probableMatchResults,
      long unmatchedInternalResults,
      long unmatchedExternalResults,
      long duplicateResults,
      long invalidResults,
      long resolvedResults,
      BigDecimal totalMonetaryDifference,
      BigDecimal matchPercentage) {}

  private record CsvRow(List<Object> values) {

    static List<String> headers() {
      return List.of(
          "result_id",
          "reconciliation_job_id",
          "original_classification",
          "current_status",
          "confidence_score",
          "amount_difference",
          "internal_transaction_id",
          "internal_external_transaction_id",
          "internal_transaction_date",
          "internal_amount",
          "internal_currency",
          "internal_description",
          "internal_reference",
          "external_transaction_id",
          "external_external_transaction_id",
          "external_transaction_date",
          "external_amount",
          "external_currency",
          "external_description",
          "external_reference");
    }

    static CsvRow from(
        ReconciliationResult result,
        Resolution resolution,
        Map<UUID, Transaction> transactionsById) {
      UUID internalId =
          resolution != null && resolution.getManualInternalTransactionId() != null
              ? resolution.getManualInternalTransactionId()
              : result.getInternalTransactionId();
      UUID externalId =
          resolution != null && resolution.getManualExternalTransactionId() != null
              ? resolution.getManualExternalTransactionId()
              : result.getExternalTransactionId();
      Transaction internal = transactionsById.get(internalId);
      Transaction external = transactionsById.get(externalId);
      return new CsvRow(
          java.util.Arrays.asList(
              result.getId(),
              result.getReconciliationJobId(),
              result.getStatus(),
              currentStatus(result, resolution),
              result.getConfidenceScore(),
              result.getAmountDifference(),
              value(internal, Transaction::getId),
              value(internal, Transaction::getExternalTransactionId),
              value(internal, Transaction::getTransactionDate),
              value(internal, Transaction::getAmount),
              value(internal, Transaction::getCurrency),
              value(internal, Transaction::getDescription),
              value(internal, Transaction::getReference),
              value(external, Transaction::getId),
              value(external, Transaction::getExternalTransactionId),
              value(external, Transaction::getTransactionDate),
              value(external, Transaction::getAmount),
              value(external, Transaction::getCurrency),
              value(external, Transaction::getDescription),
              value(external, Transaction::getReference)));
    }

    private static <T> T value(Transaction transaction, Function<Transaction, T> accessor) {
      return transaction == null ? null : accessor.apply(transaction);
    }
  }
}
