package com.reconforge.importing.infrastructure;

import com.reconforge.importing.domain.ImportBatch;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;

public interface ImportBatchRepository extends JpaRepository<ImportBatch, UUID> {}
