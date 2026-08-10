package com.reconforge.importing.application;

import com.reconforge.importing.domain.ColumnMapping;
import com.reconforge.importing.domain.ImportBatch;
import com.reconforge.importing.domain.ImportedFile;
import com.reconforge.importing.infrastructure.ColumnMappingRepository;
import com.reconforge.importing.infrastructure.ImportBatchRepository;
import com.reconforge.importing.infrastructure.ImportedFileRepository;
import java.util.UUID;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.stereotype.Service;

@Service
public class ImportQueryService {

  private final ImportBatchRepository importBatchRepository;
  private final ImportedFileRepository importedFileRepository;
  private final ColumnMappingRepository columnMappingRepository;

  public ImportQueryService(
      ImportBatchRepository importBatchRepository,
      ImportedFileRepository importedFileRepository,
      ColumnMappingRepository columnMappingRepository) {
    this.importBatchRepository = importBatchRepository;
    this.importedFileRepository = importedFileRepository;
    this.columnMappingRepository = columnMappingRepository;
  }

  @PreAuthorize("hasAnyRole('ADMIN', 'ANALYST')")
  public Page<ImportView> findAll(Pageable pageable) {
    return importBatchRepository.findAll(pageable).map(this::view);
  }

  @PreAuthorize("hasAnyRole('ADMIN', 'ANALYST')")
  public ImportView findById(UUID importId) {
    return importBatchRepository
        .findById(importId)
        .map(this::view)
        .orElseThrow(() -> new ImportNotFoundException(importId));
  }

  private ImportView view(ImportBatch batch) {
    ImportedFile file =
        importedFileRepository
            .findByImportBatchId(batch.getId())
            .orElseThrow(
                () -> new IllegalStateException("Import batch has no imported-file metadata."));
    ColumnMapping mapping =
        columnMappingRepository
            .findById(batch.getColumnMappingId())
            .orElseThrow(
                () -> new IllegalStateException("Import batch has no column-mapping metadata."));
    return new ImportView(batch, file, mapping);
  }

  public record ImportView(ImportBatch batch, ImportedFile file, ColumnMapping mapping) {}
}
