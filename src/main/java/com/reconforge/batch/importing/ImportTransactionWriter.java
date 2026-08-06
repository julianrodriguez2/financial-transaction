package com.reconforge.batch.importing;

import com.reconforge.importing.domain.ImportBatch;
import com.reconforge.importing.infrastructure.ImportBatchRepository;
import com.reconforge.transaction.domain.Transaction;
import com.reconforge.transaction.infrastructure.TransactionRepository;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.UUID;
import org.springframework.batch.item.Chunk;
import org.springframework.batch.item.ItemWriter;

public class ImportTransactionWriter implements ItemWriter<Transaction> {

  private final UUID importBatchId;
  private final TransactionRepository transactionRepository;
  private final ImportBatchRepository importBatchRepository;
  private final ImportWriteFailureInjector failureInjector;

  public ImportTransactionWriter(
      UUID importBatchId,
      TransactionRepository transactionRepository,
      ImportBatchRepository importBatchRepository,
      ImportWriteFailureInjector failureInjector) {
    this.importBatchId = importBatchId;
    this.transactionRepository = transactionRepository;
    this.importBatchRepository = importBatchRepository;
    this.failureInjector = failureInjector;
  }

  @Override
  public void write(Chunk<? extends Transaction> chunk) {
    failureInjector.beforeWrite(chunk.getItems());
    List<Transaction> newTransactions = new ArrayList<>();
    Set<String> fingerprintsInChunk = new HashSet<>();
    long duplicateRows = 0;
    for (Transaction transaction : chunk) {
      if (transactionRepository.existsByImportBatchIdAndSourceRowNumber(
          importBatchId, transaction.getSourceRowNumber())) {
        continue;
      }
      if (!fingerprintsInChunk.add(transaction.getDuplicateFingerprint())
          || transactionRepository.existsByImportBatchIdAndDuplicateFingerprint(
              importBatchId, transaction.getDuplicateFingerprint())) {
        transaction.markPotentialDuplicate();
        duplicateRows++;
      }
      newTransactions.add(transaction);
    }
    if (!newTransactions.isEmpty()) {
      transactionRepository.saveAll(newTransactions);
      ImportBatch batch =
          importBatchRepository
              .findByIdForUpdate(importBatchId)
              .orElseThrow(() -> new IllegalStateException("Import batch is missing."));
      batch.recordPersistedRows(newTransactions.size(), duplicateRows);
    }
  }
}
