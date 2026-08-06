package com.reconforge.importing.infrastructure;

import com.reconforge.importing.domain.ImportBatch;
import jakarta.persistence.LockModeType;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface ImportBatchRepository extends JpaRepository<ImportBatch, UUID> {

  @Lock(LockModeType.PESSIMISTIC_WRITE)
  @Query("select batch from ImportBatch batch where batch.id = :id")
  java.util.Optional<ImportBatch> findByIdForUpdate(@Param("id") UUID id);
}
