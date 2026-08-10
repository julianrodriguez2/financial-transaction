package com.reconforge.transaction.infrastructure;

import com.reconforge.transaction.domain.Transaction;
import java.util.List;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;

public interface TransactionRepository extends JpaRepository<Transaction, UUID> {

  boolean existsByImportBatchIdAndSourceRowNumber(UUID importBatchId, long sourceRowNumber);

  boolean existsByImportBatchIdAndDuplicateFingerprint(
      UUID importBatchId, String duplicateFingerprint);

  long countByImportBatchId(UUID importBatchId);

  List<Transaction> findAllByImportBatchIdOrderByIdAsc(UUID importBatchId);
}
