package com.reconforge.reconciliation.infrastructure;

import com.reconforge.reconciliation.domain.ReconciliationJob;
import com.reconforge.reconciliation.domain.ReconciliationJobStatus;
import jakarta.persistence.LockModeType;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface ReconciliationJobRepository extends JpaRepository<ReconciliationJob, UUID> {

  @Lock(LockModeType.PESSIMISTIC_WRITE)
  @Query("select job from ReconciliationJob job where job.id = :id")
  Optional<ReconciliationJob> findByIdForUpdate(@Param("id") UUID id);

  boolean existsByInternalImportBatchIdAndExternalImportBatchIdAndStatusIn(
      UUID internalId, UUID externalId, List<ReconciliationJobStatus> statuses);

  List<ReconciliationJob> findByInternalImportBatchIdAndExternalImportBatchIdOrderByRerunNumberDesc(
      UUID internalId, UUID externalId);

  Page<ReconciliationJob> findAllByOrderByCreatedAtDesc(Pageable pageable);

  long countByStatus(ReconciliationJobStatus status);
}
