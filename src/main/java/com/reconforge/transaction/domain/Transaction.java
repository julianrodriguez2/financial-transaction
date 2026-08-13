package com.reconforge.transaction.domain;

import com.reconforge.importing.domain.SourceType;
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
import java.time.LocalDate;
import java.util.UUID;

@Entity
@Table(name = "transactions")
public class Transaction {

  @Id
  @GeneratedValue(strategy = GenerationType.UUID)
  private UUID id;

  @Column(name = "import_batch_id", nullable = false, updatable = false)
  private UUID importBatchId;

  @Enumerated(EnumType.STRING)
  @Column(name = "source_type", nullable = false, updatable = false, length = 20)
  private SourceType sourceType;

  @Column(name = "external_transaction_id", nullable = false, updatable = false, length = 255)
  private String externalTransactionId;

  @Column(name = "transaction_date", nullable = false, updatable = false)
  private LocalDate transactionDate;

  @Column(nullable = false, updatable = false, precision = 19, scale = 4)
  private BigDecimal amount;

  @Column(nullable = false, updatable = false, length = 3, columnDefinition = "char(3)")
  private String currency;

  @Column(nullable = false, updatable = false, length = 1000)
  private String description;

  @Column(nullable = false, updatable = false, length = 255)
  private String reference;

  @Column(name = "normalized_reference", nullable = false, updatable = false, length = 255)
  private String normalizedReference;

  @Column(
      name = "duplicate_fingerprint",
      nullable = false,
      updatable = false,
      length = 64,
      columnDefinition = "char(64)")
  private String duplicateFingerprint;

  @Column(name = "source_row_number", nullable = false, updatable = false)
  private long sourceRowNumber;

  @Enumerated(EnumType.STRING)
  @Column(name = "processing_status", nullable = false, length = 30)
  private TransactionProcessingStatus processingStatus;

  @Version private long version;

  @Column(name = "created_at", nullable = false, updatable = false)
  private Instant createdAt;

  @Column(name = "updated_at", nullable = false)
  private Instant updatedAt;

  protected Transaction() {}

  public Transaction(
      UUID importBatchId,
      SourceType sourceType,
      String externalTransactionId,
      LocalDate transactionDate,
      BigDecimal amount,
      String currency,
      String description,
      String reference,
      String normalizedReference,
      String duplicateFingerprint,
      long sourceRowNumber,
      TransactionProcessingStatus processingStatus) {
    this.importBatchId = importBatchId;
    this.sourceType = sourceType;
    this.externalTransactionId = externalTransactionId;
    this.transactionDate = transactionDate;
    this.amount = amount;
    this.currency = currency;
    this.description = description;
    this.reference = reference;
    this.normalizedReference = normalizedReference;
    this.duplicateFingerprint = duplicateFingerprint;
    this.sourceRowNumber = sourceRowNumber;
    this.processingStatus = processingStatus;
    this.createdAt = Instant.now();
    this.updatedAt = createdAt;
  }

  public UUID getId() {
    return id;
  }

  public UUID getImportBatchId() {
    return importBatchId;
  }

  public SourceType getSourceType() {
    return sourceType;
  }

  public String getExternalTransactionId() {
    return externalTransactionId;
  }

  public LocalDate getTransactionDate() {
    return transactionDate;
  }

  public BigDecimal getAmount() {
    return amount;
  }

  public String getCurrency() {
    return currency;
  }

  public String getDescription() {
    return description;
  }

  public String getReference() {
    return reference;
  }

  public String getNormalizedReference() {
    return normalizedReference;
  }

  public String getDuplicateFingerprint() {
    return duplicateFingerprint;
  }

  public long getSourceRowNumber() {
    return sourceRowNumber;
  }

  public TransactionProcessingStatus getProcessingStatus() {
    return processingStatus;
  }

  public void markPotentialDuplicate() {
    processingStatus = TransactionProcessingStatus.POTENTIAL_DUPLICATE;
    updatedAt = Instant.now();
  }
}
