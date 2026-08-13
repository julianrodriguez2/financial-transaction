package com.reconforge.reconciliation.domain;

import com.fasterxml.jackson.databind.JsonNode;
import com.reconforge.matching.domain.MatchingResultStatus;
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
import org.hibernate.annotations.Immutable;
import org.hibernate.annotations.JdbcTypeCode;
import org.hibernate.type.SqlTypes;

@Entity
@Immutable
@Table(name = "reconciliation_results")
public class ReconciliationResult {
  @Id
  @GeneratedValue(strategy = GenerationType.UUID)
  private UUID id;

  @Column(name = "reconciliation_job_id", nullable = false, updatable = false)
  private UUID reconciliationJobId;

  @Column(name = "internal_transaction_id", updatable = false)
  private UUID internalTransactionId;

  @Column(name = "external_transaction_id", updatable = false)
  private UUID externalTransactionId;

  @Enumerated(EnumType.STRING)
  @Column(nullable = false, length = 30)
  private MatchingResultStatus status;

  @Column(name = "confidence_score", nullable = false, precision = 5, scale = 2)
  private BigDecimal confidenceScore;

  @JdbcTypeCode(SqlTypes.JSON)
  @Column(nullable = false, columnDefinition = "jsonb")
  private JsonNode explanation;

  @Column(name = "amount_difference", precision = 19, scale = 4)
  private BigDecimal amountDifference;

  @Column(
      name = "result_key",
      nullable = false,
      updatable = false,
      length = 64,
      columnDefinition = "char(64)")
  private String resultKey;

  @Version private long version;

  @Column(name = "created_at", nullable = false, updatable = false)
  private Instant createdAt;

  @Column(name = "updated_at", nullable = false)
  private Instant updatedAt;

  protected ReconciliationResult() {}

  public ReconciliationResult(
      UUID jobId,
      UUID internalId,
      UUID externalId,
      MatchingResultStatus status,
      BigDecimal score,
      JsonNode explanation,
      BigDecimal difference,
      String resultKey) {
    reconciliationJobId = jobId;
    internalTransactionId = internalId;
    externalTransactionId = externalId;
    this.status = status;
    confidenceScore = score;
    this.explanation = explanation;
    amountDifference = difference;
    this.resultKey = resultKey;
    createdAt = Instant.now();
    updatedAt = createdAt;
  }

  public UUID getId() {
    return id;
  }

  public UUID getReconciliationJobId() {
    return reconciliationJobId;
  }

  public UUID getInternalTransactionId() {
    return internalTransactionId;
  }

  public UUID getExternalTransactionId() {
    return externalTransactionId;
  }

  public MatchingResultStatus getStatus() {
    return status;
  }

  public BigDecimal getConfidenceScore() {
    return confidenceScore;
  }

  public JsonNode getExplanation() {
    return explanation;
  }

  public BigDecimal getAmountDifference() {
    return amountDifference;
  }

  public String getResultKey() {
    return resultKey;
  }

  public Instant getCreatedAt() {
    return createdAt;
  }

  public Instant getUpdatedAt() {
    return updatedAt;
  }
}
