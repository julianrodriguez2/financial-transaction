package com.reconforge.batch.importing;

import com.reconforge.importing.domain.ImportBatch;
import com.reconforge.importing.infrastructure.ImportBatchRepository;
import com.reconforge.transaction.domain.ImportRowError;
import com.reconforge.transaction.infrastructure.ImportRowErrorRepository;
import java.util.UUID;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

@Service
public class ImportRowErrorService {

  private final ImportRowErrorRepository errorRepository;
  private final ImportBatchRepository importBatchRepository;

  public ImportRowErrorService(
      ImportRowErrorRepository errorRepository, ImportBatchRepository importBatchRepository) {
    this.errorRepository = errorRepository;
    this.importBatchRepository = importBatchRepository;
  }

  @Transactional(propagation = Propagation.REQUIRES_NEW)
  public void record(UUID importBatchId, RowValidationException exception) {
    if (errorRepository.existsByImportBatchIdAndSourceRowNumber(
        importBatchId, exception.getSourceRowNumber())) {
      return;
    }
    errorRepository.save(
        new ImportRowError(
            importBatchId,
            exception.getSourceRowNumber(),
            exception.getCode(),
            exception.getMessage()));
    ImportBatch batch =
        importBatchRepository
            .findByIdForUpdate(importBatchId)
            .orElseThrow(() -> new IllegalStateException("Import batch is missing."));
    batch.recordInvalidRow();
  }
}
