package com.reconforge.importing.application;

import com.reconforge.audit.application.AuditService;
import com.reconforge.audit.domain.AuditEventType;
import com.reconforge.batch.importing.ImportJobLifecycleService;
import com.reconforge.importing.domain.ImportBatch;
import com.reconforge.importing.domain.ImportBatchStatus;
import com.reconforge.importing.domain.ImportedFile;
import com.reconforge.importing.infrastructure.ImportBatchRepository;
import com.reconforge.importing.infrastructure.ImportedFileRepository;
import com.reconforge.security.CurrentUser;
import com.reconforge.transaction.infrastructure.ImportRowErrorRepository;
import com.reconforge.transaction.infrastructure.TransactionRepository;
import java.util.Map;
import java.util.UUID;
import org.springframework.batch.core.Job;
import org.springframework.batch.core.JobExecution;
import org.springframework.batch.core.JobParameters;
import org.springframework.batch.core.JobParametersBuilder;
import org.springframework.batch.core.launch.JobLauncher;
import org.springframework.batch.core.repository.JobExecutionAlreadyRunningException;
import org.springframework.batch.core.repository.JobInstanceAlreadyCompleteException;
import org.springframework.batch.core.repository.JobRestartException;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.stereotype.Service;

@Service
public class ImportJobService {

  private final ImportBatchRepository importBatchRepository;
  private final ImportedFileRepository importedFileRepository;
  private final TransactionRepository transactionRepository;
  private final ImportRowErrorRepository importRowErrorRepository;
  private final ImportJobLifecycleService lifecycleService;
  private final JobLauncher jobLauncher;
  private final Job importCsvJob;
  private final AuditService auditService;

  public ImportJobService(
      ImportBatchRepository importBatchRepository,
      ImportedFileRepository importedFileRepository,
      TransactionRepository transactionRepository,
      ImportRowErrorRepository importRowErrorRepository,
      ImportJobLifecycleService lifecycleService,
      JobLauncher jobLauncher,
      @Qualifier("importCsvJob") Job importCsvJob,
      AuditService auditService) {
    this.importBatchRepository = importBatchRepository;
    this.importedFileRepository = importedFileRepository;
    this.transactionRepository = transactionRepository;
    this.importRowErrorRepository = importRowErrorRepository;
    this.lifecycleService = lifecycleService;
    this.jobLauncher = jobLauncher;
    this.importCsvJob = importCsvJob;
    this.auditService = auditService;
  }

  @PreAuthorize("hasAnyRole('ADMIN', 'ANALYST')")
  public ImportLaunch start(UUID importBatchId, CurrentUser currentUser) {
    return launch(importBatchId, currentUser, false);
  }

  @PreAuthorize("hasAnyRole('ADMIN', 'ANALYST')")
  public ImportLaunch restart(UUID importBatchId, CurrentUser currentUser) {
    return launch(importBatchId, currentUser, true);
  }

  @PreAuthorize("hasAnyRole('ADMIN', 'ANALYST')")
  public ImportProgress progress(UUID importBatchId) {
    ImportBatch batch =
        importBatchRepository
            .findById(importBatchId)
            .orElseThrow(() -> new ImportNotFoundException(importBatchId));
    return new ImportProgress(
        batch.getId(),
        batch.getStatus(),
        batch.getTotalRecords(),
        batch.getProcessedRecords(),
        batch.getInvalidRecords(),
        batch.getDuplicateRecords(),
        transactionRepository.countByImportBatchId(importBatchId),
        importRowErrorRepository.countByImportBatchId(importBatchId));
  }

  private ImportLaunch launch(UUID importBatchId, CurrentUser currentUser, boolean restart) {
    ImportBatch batch =
        importBatchRepository
            .findById(importBatchId)
            .orElseThrow(() -> new ImportNotFoundException(importBatchId));
    ImportedFile file =
        importedFileRepository
            .findByImportBatchId(importBatchId)
            .orElseThrow(() -> new ImportStateException("The import batch has no staged file."));
    if ((!restart && batch.getStatus() != ImportBatchStatus.STAGED)
        || (restart && batch.getStatus() != ImportBatchStatus.FAILED)) {
      throw new ImportStateException(
          restart
              ? "Only failed imports can be restarted."
              : "Only staged imports can be started.");
    }
    try {
      lifecycleService.begin(importBatchId, restart);
    } catch (IllegalStateException exception) {
      throw new ImportStateException(
          restart
              ? "Only failed imports can be restarted."
              : "Only staged imports can be started.");
    }
    try {
      auditService.record(
          restart ? AuditEventType.IMPORT_BATCH_RESTARTED : AuditEventType.IMPORT_BATCH_STARTED,
          currentUser.id(),
          "IMPORT_BATCH",
          importBatchId,
          Map.of("mappingVersion", batch.getColumnMappingVersion()));
      JobExecution execution = jobLauncher.run(importCsvJob, parameters(batch, file, currentUser));
      return new ImportLaunch(importBatchId, execution.getId(), execution.getStatus().name());
    } catch (JobExecutionAlreadyRunningException
        | JobRestartException
        | JobInstanceAlreadyCompleteException
        | org.springframework.batch.core.JobParametersInvalidException exception) {
      lifecycleService.failToLaunch(importBatchId, currentUser.id());
      throw new ImportStateException("The import job cannot be launched in its current state.");
    } catch (Exception exception) {
      lifecycleService.failToLaunch(importBatchId, currentUser.id());
      throw new ImportStateException("The import job could not be launched.");
    }
  }

  private JobParameters parameters(ImportBatch batch, ImportedFile file, CurrentUser currentUser) {
    return new JobParametersBuilder()
        .addString("importBatchId", batch.getId().toString())
        .addString("checksum", file.getChecksum())
        .addLong("mappingVersion", (long) batch.getColumnMappingVersion())
        .addString("storageKey", file.getStorageKey(), false)
        .addString("charset", file.getCharset(), false)
        .addString("sourceType", batch.getSourceType().name(), false)
        .addString("actorId", currentUser.id().toString(), false)
        .toJobParameters();
  }

  public record ImportLaunch(UUID importBatchId, Long jobExecutionId, String jobStatus) {}

  public record ImportProgress(
      UUID importBatchId,
      ImportBatchStatus status,
      long totalRecords,
      long processedRecords,
      long invalidRecords,
      long duplicateRecords,
      long persistedTransactions,
      long persistedRowErrors) {}
}
