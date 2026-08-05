package com.reconforge.audit.application;

import com.reconforge.audit.domain.AuditEvent;
import com.reconforge.audit.domain.AuditEventType;
import com.reconforge.audit.infrastructure.AuditEventRepository;
import com.reconforge.security.CurrentUser;
import java.util.Map;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.stereotype.Service;

@Service
public class AuditQueryService {

  private final AuditEventRepository auditEventRepository;
  private final AuditService auditService;

  public AuditQueryService(AuditEventRepository auditEventRepository, AuditService auditService) {
    this.auditEventRepository = auditEventRepository;
    this.auditService = auditService;
  }

  @PreAuthorize("hasRole('ADMIN')")
  public Page<AuditEvent> findAll(Pageable pageable, CurrentUser currentUser) {
    Page<AuditEvent> events = auditEventRepository.findAll(pageable);
    auditService.record(
        AuditEventType.AUDIT_EVENTS_VIEWED,
        currentUser.id(),
        "AUDIT_EVENTS",
        null,
        Map.of("page", pageable.getPageNumber(), "size", pageable.getPageSize()));
    return events;
  }
}
