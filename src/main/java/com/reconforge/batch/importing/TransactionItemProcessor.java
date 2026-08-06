package com.reconforge.batch.importing;

import com.reconforge.importing.domain.SourceType;
import com.reconforge.transaction.domain.Transaction;
import com.reconforge.transaction.domain.TransactionProcessingStatus;
import java.util.UUID;
import org.springframework.batch.item.ItemProcessor;

public class TransactionItemProcessor implements ItemProcessor<RawCsvTransaction, Transaction> {

  private final UUID importBatchId;
  private final SourceType sourceType;
  private final TransactionNormalizer normalizer;

  public TransactionItemProcessor(
      UUID importBatchId, SourceType sourceType, TransactionNormalizer normalizer) {
    this.importBatchId = importBatchId;
    this.sourceType = sourceType;
    this.normalizer = normalizer;
  }

  @Override
  public Transaction process(RawCsvTransaction row) {
    TransactionNormalizer.NormalizedTransaction normalized = normalizer.normalize(row);
    return new Transaction(
        importBatchId,
        sourceType,
        normalized.externalTransactionId(),
        normalized.transactionDate(),
        normalized.amount(),
        normalized.currency(),
        normalized.description(),
        normalized.reference(),
        normalized.normalizedReference(),
        normalized.duplicateFingerprint(),
        row.sourceRowNumber(),
        TransactionProcessingStatus.IMPORTED);
  }
}
