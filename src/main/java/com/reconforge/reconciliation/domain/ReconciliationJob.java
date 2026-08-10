package com.reconforge.reconciliation.domain;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import jakarta.persistence.Version;
import java.math.BigDecimal;
import java.time.Instant;
import java.util.UUID;

@Entity
@Table(name = "reconciliation_jobs")
public class ReconciliationJob {

  @Id
  @GeneratedValue(strategy = GenerationType.UUID)
  private UUID id;

  @Column(name = "internal_import_batch_id", nullable = false, updatable = false)
  private UUID internalImportBatchId;

  @Column(name = "external_import_batch_id", nullable = false, updatable = false)
  private UUID externalImportBatchId;

  @Column(name = "matching_rule_snapshot_id", nullable = false, updatable = false)
  private UUID matchingRuleSnapshotId;

  @Column(name = "rerun_number", nullable = false, updatable = false)
  private int rerunNumber;

  @Enumerated(EnumType.STRING)
  @Column(nullable = false, length = 30)
  private ReconciliationJobStatus status;

  @Column(name = "processed_results", nullable = false)
  private long processedResults;

  @Column(name = "total_results", nullable = false)
  private long totalResults;

  @Column(name = "matched_results", nullable = false)
  private long matchedResults;

  @Column(name = "probable_results", nullable = false)
  private long probableResults;

  @Column(name = "unmatched_internal_results", nullable = false)
  private long unmatchedInternalResults;

  @Column(name = "unmatched_external_results", nullable = false)
  private long unmatchedExternalResults;

  @Column(name = "duplicate_results", nullable = false)
  private long duplicateResults;

  @Column(name = "invalid_results", nullable = false)
  private long invalidResults;

  @Column(name = "total_monetary_difference", nullable = false, precision = 19, scale = 4)
  private BigDecimal totalMonetaryDifference;

  @Version private long version;

  @Column(name = "created_at", nullable = false, updatable = false)
  private Instant createdAt;

  @Column(name = "started_at")
  private Instant startedAt;

  @Column(name = "completed_at")
  private Instant completedAt;

  @Column(name = "updated_at", nullable = false)
  private Instant updatedAt;

  protected ReconciliationJob() {}

  public ReconciliationJob(
      UUID internalImportBatchId,
      UUID externalImportBatchId,
      UUID matchingRuleSnapshotId,
      int rerunNumber) {
    this.internalImportBatchId = internalImportBatchId;
    this.externalImportBatchId = externalImportBatchId;
    this.matchingRuleSnapshotId = matchingRuleSnapshotId;
    this.rerunNumber = rerunNumber;
    this.status = ReconciliationJobStatus.PENDING;
    this.totalMonetaryDifference = BigDecimal.ZERO.setScale(4);
    this.createdAt = Instant.now();
    this.updatedAt = createdAt;
  }

  public UUID getId() {
    return id;
  }

  public UUID getInternalImportBatchId() {
    return internalImportBatchId;
  }

  public UUID getExternalImportBatchId() {
    return externalImportBatchId;
  }

  public UUID getMatchingRuleSnapshotId() {
    return matchingRuleSnapshotId;
  }

  public int getRerunNumber() {
    return rerunNumber;
  }

  public ReconciliationJobStatus getStatus() {
    return status;
  }

  public long getProcessedResults() {
    return processedResults;
  }

  public long getTotalResults() {
    return totalResults;
  }

  public long getMatchedResults() {
    return matchedResults;
  }

  public long getProbableResults() {
    return probableResults;
  }

  public long getUnmatchedInternalResults() {
    return unmatchedInternalResults;
  }

  public long getUnmatchedExternalResults() {
    return unmatchedExternalResults;
  }

  public long getDuplicateResults() {
    return duplicateResults;
  }

  public long getInvalidResults() {
    return invalidResults;
  }

  public BigDecimal getTotalMonetaryDifference() {
    return totalMonetaryDifference;
  }

  public Instant getCreatedAt() {
    return createdAt;
  }

  public Instant getStartedAt() {
    return startedAt;
  }

  public Instant getCompletedAt() {
    return completedAt;
  }

  public Instant getUpdatedAt() {
    return updatedAt;
  }

  public void begin(boolean restart) {
    if ((!restart && status != ReconciliationJobStatus.PENDING)
        || (restart && status != ReconciliationJobStatus.FAILED)) {
      throw new IllegalStateException("Reconciliation job is not startable.");
    }
    status = ReconciliationJobStatus.RUNNING;
    startedAt = Instant.now();
    updatedAt = startedAt;
  }

  public void complete(Statistics statistics) {
    if (status != ReconciliationJobStatus.RUNNING) return;
    totalResults = statistics.totalResults();
    processedResults = totalResults;
    matchedResults = statistics.matchedResults();
    probableResults = statistics.probableResults();
    unmatchedInternalResults = statistics.unmatchedInternalResults();
    unmatchedExternalResults = statistics.unmatchedExternalResults();
    duplicateResults = statistics.duplicateResults();
    invalidResults = statistics.invalidResults();
    totalMonetaryDifference = statistics.totalMonetaryDifference();
    status = ReconciliationJobStatus.COMPLETED;
    completedAt = Instant.now();
    updatedAt = completedAt;
  }

  public void fail() {
    if (status == ReconciliationJobStatus.RUNNING) {
      status = ReconciliationJobStatus.FAILED;
      updatedAt = Instant.now();
    }
  }

  public void recordProgress(long processedResults) {
    if (status == ReconciliationJobStatus.RUNNING && processedResults > this.processedResults) {
      this.processedResults = processedResults;
      updatedAt = Instant.now();
    }
  }

  public record Statistics(
      long totalResults,
      long matchedResults,
      long probableResults,
      long unmatchedInternalResults,
      long unmatchedExternalResults,
      long duplicateResults,
      long invalidResults,
      BigDecimal totalMonetaryDifference) {}
}
