package com.reconforge.transaction.domain;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import java.time.Instant;
import java.util.UUID;

@Entity
@Table(name = "import_row_errors")
public class ImportRowError {

  @Id
  @GeneratedValue(strategy = GenerationType.UUID)
  private UUID id;

  @Column(name = "import_batch_id", nullable = false, updatable = false)
  private UUID importBatchId;

  @Column(name = "source_row_number", nullable = false, updatable = false)
  private long sourceRowNumber;

  @Column(name = "error_code", nullable = false, updatable = false, length = 100)
  private String errorCode;

  @Column(name = "safe_message", nullable = false, updatable = false, length = 500)
  private String safeMessage;

  @Column(name = "created_at", nullable = false, updatable = false)
  private Instant createdAt;

  protected ImportRowError() {}

  public ImportRowError(
      UUID importBatchId, long sourceRowNumber, String errorCode, String safeMessage) {
    this.importBatchId = importBatchId;
    this.sourceRowNumber = sourceRowNumber;
    this.errorCode = errorCode;
    this.safeMessage = safeMessage;
    this.createdAt = Instant.now();
  }

  public UUID getId() {
    return id;
  }

  public UUID getImportBatchId() {
    return importBatchId;
  }

  public long getSourceRowNumber() {
    return sourceRowNumber;
  }

  public String getErrorCode() {
    return errorCode;
  }

  public String getSafeMessage() {
    return safeMessage;
  }

  public Instant getCreatedAt() {
    return createdAt;
  }
}
