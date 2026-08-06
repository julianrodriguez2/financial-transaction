package com.reconforge.importing.infrastructure;

import com.reconforge.importing.domain.ImportedFile;
import com.reconforge.importing.domain.SourceType;
import java.util.Optional;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;

public interface ImportedFileRepository extends JpaRepository<ImportedFile, UUID> {

  Optional<ImportedFile> findBySourceTypeAndChecksum(SourceType sourceType, String checksum);

  Optional<ImportedFile> findByImportBatchId(UUID importBatchId);
}
