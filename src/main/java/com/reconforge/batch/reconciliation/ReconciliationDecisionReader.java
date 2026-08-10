package com.reconforge.batch.reconciliation;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.reconforge.matching.application.DeterministicMatchingEngine;
import com.reconforge.matching.domain.MatchTransaction;
import com.reconforge.matching.domain.MatchingDecision;
import com.reconforge.matching.domain.MatchingRuleConfig;
import com.reconforge.matching.infrastructure.MatchingRuleSnapshotRepository;
import com.reconforge.reconciliation.domain.ReconciliationJob;
import com.reconforge.reconciliation.infrastructure.ReconciliationJobRepository;
import com.reconforge.transaction.domain.Transaction;
import com.reconforge.transaction.infrastructure.TransactionRepository;
import java.math.BigDecimal;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.stream.Collectors;
import java.util.stream.Stream;
import org.springframework.batch.item.ExecutionContext;
import org.springframework.batch.item.ItemStreamReader;

public class ReconciliationDecisionReader implements ItemStreamReader<ReconciliationEnvelope> {

  private static final String NEXT_KEY = "reconciliation.next-decision";

  private final UUID reconciliationJobId;
  private final ReconciliationJobRepository jobRepository;
  private final TransactionRepository transactionRepository;
  private final MatchingRuleSnapshotRepository snapshotRepository;
  private final DeterministicMatchingEngine engine;
  private final ObjectMapper objectMapper;
  private List<ReconciliationEnvelope> decisions = List.of();
  private int next;

  public ReconciliationDecisionReader(
      UUID reconciliationJobId,
      ReconciliationJobRepository jobRepository,
      TransactionRepository transactionRepository,
      MatchingRuleSnapshotRepository snapshotRepository,
      DeterministicMatchingEngine engine,
      ObjectMapper objectMapper) {
    this.reconciliationJobId = reconciliationJobId;
    this.jobRepository = jobRepository;
    this.transactionRepository = transactionRepository;
    this.snapshotRepository = snapshotRepository;
    this.engine = engine;
    this.objectMapper = objectMapper;
  }

  @Override
  public void open(ExecutionContext context) {
    next = context.getInt(NEXT_KEY, 0);
    ReconciliationJob job =
        jobRepository
            .findById(reconciliationJobId)
            .orElseThrow(() -> new IllegalStateException("Reconciliation job is missing."));
    MatchingRuleConfig config = loadRuleSnapshot(job);
    List<Transaction> internal =
        transactionRepository.findAllByImportBatchIdOrderByIdAsc(job.getInternalImportBatchId());
    List<Transaction> external =
        transactionRepository.findAllByImportBatchIdOrderByIdAsc(job.getExternalImportBatchId());
    Map<UUID, Transaction> transactionsById =
        Stream.concat(internal.stream(), external.stream())
            .collect(Collectors.toMap(Transaction::getId, transaction -> transaction));
    decisions =
        engine
            .evaluate(
                internal.stream().map(this::view).toList(),
                external.stream().map(this::view).toList(),
                config)
            .stream()
            .map(
                decision ->
                    new ReconciliationEnvelope(decision, difference(decision, transactionsById)))
            .toList();
  }

  @Override
  public ReconciliationEnvelope read() {
    return next < decisions.size() ? decisions.get(next++) : null;
  }

  @Override
  public void update(ExecutionContext context) {
    context.putInt(NEXT_KEY, next);
  }

  @Override
  public void close() {
    decisions = List.of();
  }

  private MatchingRuleConfig loadRuleSnapshot(ReconciliationJob job) {
    try {
      return objectMapper.treeToValue(
          snapshotRepository
              .findById(job.getMatchingRuleSnapshotId())
              .orElseThrow(() -> new IllegalStateException("Rule snapshot is missing."))
              .getConfiguration(),
          MatchingRuleConfig.class);
    } catch (JsonProcessingException exception) {
      throw new IllegalStateException("Rule snapshot is invalid.", exception);
    }
  }

  private MatchTransaction view(Transaction transaction) {
    return new MatchTransaction(
        transaction.getId(),
        transaction.getExternalTransactionId(),
        transaction.getTransactionDate(),
        transaction.getAmount(),
        transaction.getCurrency(),
        transaction.getNormalizedReference(),
        transaction.getDuplicateFingerprint(),
        true);
  }

  private BigDecimal difference(
      MatchingDecision decision, Map<UUID, Transaction> transactionsById) {
    if (decision.internalTransactionId() == null || decision.externalTransactionId() == null) {
      return null;
    }
    return transactionsById
        .get(decision.internalTransactionId())
        .getAmount()
        .subtract(transactionsById.get(decision.externalTransactionId()).getAmount())
        .setScale(4);
  }
}
