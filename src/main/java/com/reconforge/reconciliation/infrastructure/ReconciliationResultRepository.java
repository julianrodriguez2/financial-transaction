package com.reconforge.reconciliation.infrastructure;

import com.reconforge.reconciliation.domain.ReconciliationResult;
import java.util.List;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.JpaSpecificationExecutor;

public interface ReconciliationResultRepository
    extends JpaRepository<ReconciliationResult, UUID>,
        JpaSpecificationExecutor<ReconciliationResult> {

  boolean existsByReconciliationJobIdAndResultKey(UUID jobId, String resultKey);

  List<ReconciliationResult> findAllByReconciliationJobId(UUID jobId);

  long countByReconciliationJobId(UUID jobId);
}
