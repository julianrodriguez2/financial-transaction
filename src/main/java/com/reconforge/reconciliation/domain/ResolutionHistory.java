package com.reconforge.reconciliation.domain;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import java.time.Instant;
import java.util.UUID;
import org.hibernate.annotations.Immutable;

@Entity
@Immutable
@Table(name = "resolution_history")
public class ResolutionHistory {

  @Id
  @GeneratedValue(strategy = GenerationType.UUID)
  private UUID id;

  @Column(name = "resolution_id", nullable = false, updatable = false)
  private UUID resolutionId;

  @Column(name = "reconciliation_result_id", nullable = false, updatable = false)
  private UUID reconciliationResultId;

  @Enumerated(EnumType.STRING)
  @Column(name = "event_type", nullable = false, updatable = false, length = 30)
  private ResolutionEventType eventType;

  @Enumerated(EnumType.STRING)
  @Column(nullable = false, updatable = false, length = 30)
  private ResolutionStatus status;

  @Column(name = "actor_id", nullable = false, updatable = false)
  private UUID actorId;

  @Column(nullable = false, updatable = false, length = 1000)
  private String note;

  @Column(name = "resolution_version", nullable = false, updatable = false)
  private long resolutionVersion;

  @Column(name = "created_at", nullable = false, updatable = false)
  private Instant createdAt;

  protected ResolutionHistory() {}

  public ResolutionHistory(
      UUID resolutionId,
      UUID reconciliationResultId,
      ResolutionEventType eventType,
      ResolutionStatus status,
      UUID actorId,
      String note,
      long resolutionVersion) {
    this.resolutionId = resolutionId;
    this.reconciliationResultId = reconciliationResultId;
    this.eventType = eventType;
    this.status = status;
    this.actorId = actorId;
    this.note = note;
    this.resolutionVersion = resolutionVersion;
    this.createdAt = Instant.now();
  }

  public UUID getId() {
    return id;
  }

  public UUID getResolutionId() {
    return resolutionId;
  }

  public UUID getReconciliationResultId() {
    return reconciliationResultId;
  }

  public ResolutionEventType getEventType() {
    return eventType;
  }

  public ResolutionStatus getStatus() {
    return status;
  }

  public UUID getActorId() {
    return actorId;
  }

  public String getNote() {
    return note;
  }

  public long getResolutionVersion() {
    return resolutionVersion;
  }

  public Instant getCreatedAt() {
    return createdAt;
  }
}
