package com.reconforge.audit.application;

import com.reconforge.audit.domain.AuditEvent;
import com.reconforge.audit.domain.AuditEventType;
import com.reconforge.audit.infrastructure.AuditEventRepository;
import com.reconforge.security.RequestIdProvider;
import java.time.Clock;
import java.util.Map;
import java.util.UUID;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

@Service
public class AuditService {

  private final AuditEventRepository auditEventRepository;
  private final AuditMetadataSanitizer metadataSanitizer;
  private final RequestIdProvider requestIdProvider;
  private final Clock clock;

  public AuditService(
      AuditEventRepository auditEventRepository,
      AuditMetadataSanitizer metadataSanitizer,
      RequestIdProvider requestIdProvider,
      Clock clock) {
    this.auditEventRepository = auditEventRepository;
    this.metadataSanitizer = metadataSanitizer;
    this.requestIdProvider = requestIdProvider;
    this.clock = clock;
  }

  @Transactional(propagation = Propagation.REQUIRES_NEW)
  public void record(
      AuditEventType eventType,
      UUID actorId,
      String targetType,
      UUID targetId,
      Map<String, ?> metadata) {
    auditEventRepository.save(
        new AuditEvent(
            eventType,
            actorId,
            targetType,
            targetId,
            requestIdProvider.currentRequestId(),
            metadataSanitizer.sanitize(metadata),
            clock.instant()));
  }
}
