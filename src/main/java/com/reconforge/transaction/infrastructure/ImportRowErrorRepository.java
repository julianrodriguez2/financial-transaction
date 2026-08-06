package com.reconforge.transaction.infrastructure;

import com.reconforge.transaction.domain.ImportRowError;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;

public interface ImportRowErrorRepository extends JpaRepository<ImportRowError, UUID> {

  boolean existsByImportBatchIdAndSourceRowNumber(UUID importBatchId, long sourceRowNumber);

  long countByImportBatchId(UUID importBatchId);
}
