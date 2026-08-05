package com.reconforge.audit.domain;

import com.fasterxml.jackson.databind.JsonNode;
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
import org.hibernate.annotations.JdbcTypeCode;
import org.hibernate.type.SqlTypes;

@Entity
@Immutable
@Table(name = "audit_events")
public class AuditEvent {

  @Id
  @GeneratedValue(strategy = GenerationType.UUID)
  private UUID id;

  @Enumerated(EnumType.STRING)
  @Column(name = "event_type", nullable = false, length = 64, updatable = false)
  private AuditEventType eventType;

  @Column(name = "actor_id", updatable = false)
  private UUID actorId;

  @Column(name = "target_type", nullable = false, length = 100, updatable = false)
  private String targetType;

  @Column(name = "target_id", updatable = false)
  private UUID targetId;

  @Column(name = "request_id", nullable = false, length = 100, updatable = false)
  private String requestId;

  @JdbcTypeCode(SqlTypes.JSON)
  @Column(name = "metadata", nullable = false, columnDefinition = "jsonb", updatable = false)
  private JsonNode metadata;

  @Column(name = "created_at", nullable = false, updatable = false)
  private Instant createdAt;

  protected AuditEvent() {}

  public AuditEvent(
      AuditEventType eventType,
      UUID actorId,
      String targetType,
      UUID targetId,
      String requestId,
      JsonNode metadata,
      Instant createdAt) {
    this.eventType = eventType;
    this.actorId = actorId;
    this.targetType = targetType;
    this.targetId = targetId;
    this.requestId = requestId;
    this.metadata = metadata;
    this.createdAt = createdAt;
  }

  public UUID getId() {
    return id;
  }

  public AuditEventType getEventType() {
    return eventType;
  }

  public UUID getActorId() {
    return actorId;
  }

  public String getTargetType() {
    return targetType;
  }

  public UUID getTargetId() {
    return targetId;
  }

  public String getRequestId() {
    return requestId;
  }

  public JsonNode getMetadata() {
    return metadata;
  }

  public Instant getCreatedAt() {
    return createdAt;
  }
}
