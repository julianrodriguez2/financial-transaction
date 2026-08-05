package com.reconforge.audit.api;

import com.fasterxml.jackson.databind.JsonNode;
import com.reconforge.audit.application.AuditQueryService;
import com.reconforge.audit.domain.AuditEvent;
import com.reconforge.audit.domain.AuditEventType;
import com.reconforge.security.CurrentUserProvider;
import java.time.Instant;
import java.util.UUID;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.web.PageableDefault;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/audit-events")
public class AuditEventsController {

  private final AuditQueryService auditQueryService;
  private final CurrentUserProvider currentUserProvider;

  public AuditEventsController(
      AuditQueryService auditQueryService, CurrentUserProvider currentUserProvider) {
    this.auditQueryService = auditQueryService;
    this.currentUserProvider = currentUserProvider;
  }

  @GetMapping
  public Page<AuditEventResponse> findAll(@PageableDefault(size = 25) Pageable pageable) {
    return auditQueryService
        .findAll(pageable, currentUserProvider.requireCurrentUser())
        .map(AuditEventResponse::from);
  }

  public record AuditEventResponse(
      UUID id,
      AuditEventType eventType,
      UUID actorId,
      String targetType,
      UUID targetId,
      String requestId,
      JsonNode metadata,
      Instant createdAt) {

    static AuditEventResponse from(AuditEvent event) {
      return new AuditEventResponse(
          event.getId(),
          event.getEventType(),
          event.getActorId(),
          event.getTargetType(),
          event.getTargetId(),
          event.getRequestId(),
          event.getMetadata(),
          event.getCreatedAt());
    }
  }
}
