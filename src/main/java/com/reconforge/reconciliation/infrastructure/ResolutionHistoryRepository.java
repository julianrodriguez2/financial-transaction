package com.reconforge.reconciliation.infrastructure;

import com.reconforge.reconciliation.domain.ResolutionHistory;
import java.util.List;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;

public interface ResolutionHistoryRepository extends JpaRepository<ResolutionHistory, UUID> {

  List<ResolutionHistory> findAllByReconciliationResultIdOrderByCreatedAtAsc(
      UUID reconciliationResultId);
}
