package com.reconforge.importing.application;

import com.reconforge.importing.domain.ColumnMapping;
import com.reconforge.importing.domain.ImportBatch;
import com.reconforge.importing.domain.ImportedFile;
import com.reconforge.importing.domain.SourceType;
import com.reconforge.importing.infrastructure.ImportBatchRepository;
import com.reconforge.importing.infrastructure.ImportedFileRepository;
import java.util.UUID;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

@Service
public class ImportRegistrationPersistence {

  private final ImportBatchRepository importBatchRepository;
  private final ImportedFileRepository importedFileRepository;

  public ImportRegistrationPersistence(
      ImportBatchRepository importBatchRepository, ImportedFileRepository importedFileRepository) {
    this.importBatchRepository = importBatchRepository;
    this.importedFileRepository = importedFileRepository;
  }

  @Transactional
  public RegisteredImport persist(
      UUID ownerId,
      SourceType sourceType,
      ColumnMapping mapping,
      String storageKey,
      String displayName,
      String checksum,
      long byteSize,
      long rowCount,
      String charset) {
    ImportBatch batch =
        importBatchRepository.save(new ImportBatch(ownerId, sourceType, mapping, rowCount));
    ImportedFile importedFile =
        importedFileRepository.saveAndFlush(
            new ImportedFile(
                batch.getId(),
                sourceType,
                storageKey,
                displayName,
                checksum,
                byteSize,
                rowCount,
                charset));
    return new RegisteredImport(batch, importedFile);
  }

  @Transactional(propagation = Propagation.REQUIRES_NEW)
  public void remove(UUID importBatchId) {
    importedFileRepository
        .findByImportBatchId(importBatchId)
        .ifPresent(importedFileRepository::delete);
    importBatchRepository.deleteById(importBatchId);
  }

  public record RegisteredImport(ImportBatch batch, ImportedFile file) {}
}
