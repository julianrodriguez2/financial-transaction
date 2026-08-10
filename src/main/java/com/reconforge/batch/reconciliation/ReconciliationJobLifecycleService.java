package com.reconforge.batch.reconciliation;

import com.reconforge.audit.application.AuditService;
import com.reconforge.audit.domain.AuditEventType;
import com.reconforge.matching.domain.MatchingResultStatus;
import com.reconforge.reconciliation.domain.ReconciliationJob;
import com.reconforge.reconciliation.domain.ReconciliationResult;
import com.reconforge.reconciliation.infrastructure.ReconciliationJobRepository;
import com.reconforge.reconciliation.infrastructure.ReconciliationResultRepository;
import java.math.BigDecimal;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.springframework.batch.core.BatchStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

@Service
public class ReconciliationJobLifecycleService {

  private final ReconciliationJobRepository jobs;
  private final ReconciliationResultRepository results;
  private final AuditService audit;

  public ReconciliationJobLifecycleService(
      ReconciliationJobRepository jobs,
      ReconciliationResultRepository results,
      AuditService audit) {
    this.jobs = jobs;
    this.results = results;
    this.audit = audit;
  }

  @Transactional
  public void begin(UUID id, boolean restart) {
    jobs.findByIdForUpdate(id)
        .orElseThrow(() -> new IllegalArgumentException("Reconciliation job does not exist."))
        .begin(restart);
  }

  @Transactional(propagation = Propagation.REQUIRES_NEW)
  public void updateProgress(UUID id, long processedResults) {
    jobs.findByIdForUpdate(id)
        .orElseThrow(() -> new IllegalStateException("Reconciliation job is missing."))
        .recordProgress(processedResults);
  }

  @Transactional(propagation = Propagation.REQUIRES_NEW)
  public void complete(UUID id, UUID actorId, BatchStatus status) {
    ReconciliationJob job =
        jobs.findByIdForUpdate(id)
            .orElseThrow(() -> new IllegalStateException("Reconciliation job is missing."));
    if (status == BatchStatus.COMPLETED) {
      completeJob(job, id, actorId);
      return;
    }
    job.fail();
    audit.record(
        AuditEventType.RECONCILIATION_FAILED,
        actorId,
        "RECONCILIATION_JOB",
        id,
        Map.of("batchStatus", status.name()));
  }

  @Transactional(propagation = Propagation.REQUIRES_NEW)
  public void failToLaunch(UUID id, UUID actorId) {
    ReconciliationJob job = jobs.findByIdForUpdate(id).orElseThrow();
    job.fail();
    audit.record(
        AuditEventType.RECONCILIATION_FAILED,
        actorId,
        "RECONCILIATION_JOB",
        id,
        Map.of("batchStatus", "LAUNCH_FAILED"));
  }

  private void completeJob(ReconciliationJob job, UUID jobId, UUID actorId) {
    List<ReconciliationResult> rows = results.findAllByReconciliationJobId(jobId);
    long matched = count(rows, MatchingResultStatus.MATCHED);
    long probable = count(rows, MatchingResultStatus.PROBABLE_MATCH);
    long unmatchedInternal = count(rows, MatchingResultStatus.UNMATCHED_INTERNAL);
    long unmatchedExternal = count(rows, MatchingResultStatus.UNMATCHED_EXTERNAL);
    long duplicate = count(rows, MatchingResultStatus.DUPLICATE);
    long invalid = count(rows, MatchingResultStatus.INVALID);
    BigDecimal difference =
        rows.stream()
            .map(
                row ->
                    row.getAmountDifference() == null ? BigDecimal.ZERO : row.getAmountDifference())
            .reduce(BigDecimal.ZERO, BigDecimal::add)
            .setScale(4);
    job.complete(
        new ReconciliationJob.Statistics(
            rows.size(),
            matched,
            probable,
            unmatchedInternal,
            unmatchedExternal,
            duplicate,
            invalid,
            difference));
    audit.record(
        AuditEventType.RECONCILIATION_COMPLETED,
        actorId,
        "RECONCILIATION_JOB",
        jobId,
        Map.of(
            "totalResults", rows.size(),
            "matchedResults", matched,
            "probableResults", probable));
  }

  private long count(List<ReconciliationResult> rows, MatchingResultStatus status) {
    return rows.stream().filter(row -> row.getStatus() == status).count();
  }
}
