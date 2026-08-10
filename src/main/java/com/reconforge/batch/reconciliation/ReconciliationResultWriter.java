package com.reconforge.batch.reconciliation;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.reconforge.reconciliation.domain.ReconciliationResult;
import com.reconforge.reconciliation.infrastructure.ReconciliationResultRepository;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.ArrayList;
import java.util.HexFormat;
import java.util.List;
import java.util.UUID;
import org.springframework.batch.item.Chunk;
import org.springframework.batch.item.ItemWriter;

public class ReconciliationResultWriter implements ItemWriter<ReconciliationEnvelope> {

  private final UUID jobId;
  private final ReconciliationResultRepository repository;
  private final ObjectMapper objectMapper;
  private final ReconciliationWriteFailureInjector failureInjector;

  public ReconciliationResultWriter(
      UUID jobId,
      ReconciliationResultRepository repository,
      ObjectMapper objectMapper,
      ReconciliationWriteFailureInjector failureInjector) {
    this.jobId = jobId;
    this.repository = repository;
    this.objectMapper = objectMapper;
    this.failureInjector = failureInjector;
  }

  @Override
  public void write(Chunk<? extends ReconciliationEnvelope> chunk) {
    failureInjector.beforeWrite(chunk.getItems());
    List<ReconciliationResult> newResults = new ArrayList<>();
    for (ReconciliationEnvelope envelope : chunk) {
      String key = resultKey(envelope);
      if (!repository.existsByReconciliationJobIdAndResultKey(jobId, key)) {
        var decision = envelope.decision();
        newResults.add(
            new ReconciliationResult(
                jobId,
                decision.internalTransactionId(),
                decision.externalTransactionId(),
                decision.status(),
                decision.confidence(),
                objectMapper.valueToTree(decision.explanation()),
                envelope.amountDifference(),
                key));
      }
    }
    if (!newResults.isEmpty()) {
      repository.saveAll(newResults);
    }
  }

  private String resultKey(ReconciliationEnvelope envelope) {
    var decision = envelope.decision();
    String input =
        jobId
            + "|"
            + decision.status()
            + "|"
            + decision.internalTransactionId()
            + "|"
            + decision.externalTransactionId();
    try {
      return HexFormat.of()
          .formatHex(
              MessageDigest.getInstance("SHA-256").digest(input.getBytes(StandardCharsets.UTF_8)));
    } catch (NoSuchAlgorithmException exception) {
      throw new IllegalStateException("SHA-256 is unavailable.", exception);
    }
  }
}
