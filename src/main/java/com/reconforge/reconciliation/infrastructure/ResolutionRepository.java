package com.reconforge.reconciliation.infrastructure;

import com.reconforge.reconciliation.domain.Resolution;
import jakarta.persistence.LockModeType;
import java.util.Collection;
import java.util.Optional;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface ResolutionRepository extends JpaRepository<Resolution, UUID> {

  Optional<Resolution> findByReconciliationResultId(UUID reconciliationResultId);

  java.util.List<Resolution> findAllByReconciliationResultIdIn(
      Collection<UUID> reconciliationResultIds);

  @Lock(LockModeType.PESSIMISTIC_WRITE)
  @Query(
      "select resolution from Resolution resolution where resolution.reconciliationResultId = :resultId")
  Optional<Resolution> findByReconciliationResultIdForUpdate(@Param("resultId") UUID resultId);
}
