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
import java.time.Instant;
import java.util.UUID;

@Entity
@Table(name = "resolutions")
public class Resolution {

  @Id
  @GeneratedValue(strategy = GenerationType.UUID)
  private UUID id;

  @Column(name = "reconciliation_result_id", nullable = false, updatable = false)
  private UUID reconciliationResultId;

  @Column(name = "reconciliation_job_id", nullable = false, updatable = false)
  private UUID reconciliationJobId;

  @Enumerated(EnumType.STRING)
  @Column(nullable = false, length = 30)
  private ResolutionStatus status;

  @Column(name = "manual_internal_transaction_id", updatable = false)
  private UUID manualInternalTransactionId;

  @Column(name = "manual_external_transaction_id", updatable = false)
  private UUID manualExternalTransactionId;

  @Column(name = "resolution_note", nullable = false, length = 1000)
  private String resolutionNote;

  @Version private long version;

  @Column(name = "created_at", nullable = false, updatable = false)
  private Instant createdAt;

  @Column(name = "updated_at", nullable = false)
  private Instant updatedAt;

  @Column(name = "resolved_at")
  private Instant resolvedAt;

  protected Resolution() {}

  private Resolution(
      UUID reconciliationResultId,
      UUID reconciliationJobId,
      ResolutionStatus status,
      UUID manualInternalTransactionId,
      UUID manualExternalTransactionId,
      String resolutionNote) {
    this.reconciliationResultId = reconciliationResultId;
    this.reconciliationJobId = reconciliationJobId;
    this.status = status;
    this.manualInternalTransactionId = manualInternalTransactionId;
    this.manualExternalTransactionId = manualExternalTransactionId;
    this.resolutionNote = resolutionNote;
    this.createdAt = Instant.now();
    this.updatedAt = createdAt;
  }

  public static Resolution manualLink(
      UUID resultId, UUID jobId, UUID internalId, UUID externalId, String note) {
    return new Resolution(
        resultId, jobId, ResolutionStatus.MANUALLY_LINKED, internalId, externalId, note);
  }

  public static Resolution resolve(UUID resultId, UUID jobId, String note) {
    Resolution resolution =
        new Resolution(resultId, jobId, ResolutionStatus.RESOLVED, null, null, note);
    resolution.resolvedAt = resolution.createdAt;
    return resolution;
  }

  public void resolve(String note) {
    if (status != ResolutionStatus.MANUALLY_LINKED) {
      throw new IllegalStateException("Only a manually linked result can transition to resolved.");
    }
    status = ResolutionStatus.RESOLVED;
    resolutionNote = note;
    resolvedAt = Instant.now();
    updatedAt = resolvedAt;
  }

  public UUID getId() {
    return id;
  }

  public UUID getReconciliationResultId() {
    return reconciliationResultId;
  }

  public UUID getReconciliationJobId() {
    return reconciliationJobId;
  }

  public ResolutionStatus getStatus() {
    return status;
  }

  public UUID getManualInternalTransactionId() {
    return manualInternalTransactionId;
  }

  public UUID getManualExternalTransactionId() {
    return manualExternalTransactionId;
  }

  public String getResolutionNote() {
    return resolutionNote;
  }

  public long getVersion() {
    return version;
  }

  public Instant getCreatedAt() {
    return createdAt;
  }

  public Instant getUpdatedAt() {
    return updatedAt;
  }

  public Instant getResolvedAt() {
    return resolvedAt;
  }
}
