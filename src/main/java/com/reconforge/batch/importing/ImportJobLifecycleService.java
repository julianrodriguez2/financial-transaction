package com.reconforge.batch.importing;

import com.reconforge.audit.application.AuditService;
import com.reconforge.audit.domain.AuditEventType;
import com.reconforge.importing.domain.ImportBatch;
import com.reconforge.importing.infrastructure.ImportBatchRepository;
import java.util.Map;
import java.util.UUID;
import org.springframework.batch.core.BatchStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

@Service
public class ImportJobLifecycleService {

  private final ImportBatchRepository importBatchRepository;
  private final AuditService auditService;

  public ImportJobLifecycleService(
      ImportBatchRepository importBatchRepository, AuditService auditService) {
    this.importBatchRepository = importBatchRepository;
    this.auditService = auditService;
  }

  @Transactional
  public void begin(UUID importBatchId, boolean restart) {
    ImportBatch batch =
        importBatchRepository
            .findByIdForUpdate(importBatchId)
            .orElseThrow(() -> new IllegalArgumentException("The import batch does not exist."));
    batch.beginImport(restart);
  }

  @Transactional(propagation = Propagation.REQUIRES_NEW)
  public void complete(UUID importBatchId, UUID actorId, BatchStatus batchStatus) {
    ImportBatch batch =
        importBatchRepository
            .findByIdForUpdate(importBatchId)
            .orElseThrow(() -> new IllegalStateException("Import batch is missing."));
    if (batchStatus == BatchStatus.COMPLETED) {
      batch.completeImport();
      auditService.record(
          AuditEventType.IMPORT_BATCH_COMPLETED,
          actorId,
          "IMPORT_BATCH",
          importBatchId,
          Map.of(
              "processedRecords", batch.getProcessedRecords(),
              "invalidRecords", batch.getInvalidRecords(),
              "duplicateRecords", batch.getDuplicateRecords()));
    } else {
      batch.failImport();
      auditService.record(
          AuditEventType.IMPORT_BATCH_FAILED,
          actorId,
          "IMPORT_BATCH",
          importBatchId,
          Map.of("batchStatus", batchStatus.name()));
    }
  }

  @Transactional(propagation = Propagation.REQUIRES_NEW)
  public void failToLaunch(UUID importBatchId, UUID actorId) {
    ImportBatch batch =
        importBatchRepository
            .findByIdForUpdate(importBatchId)
            .orElseThrow(() -> new IllegalStateException("Import batch is missing."));
    batch.failImport();
    auditService.record(
        AuditEventType.IMPORT_BATCH_FAILED,
        actorId,
        "IMPORT_BATCH",
        importBatchId,
        Map.of("batchStatus", "LAUNCH_FAILED"));
  }
}
