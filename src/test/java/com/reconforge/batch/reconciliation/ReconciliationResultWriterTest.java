package com.reconforge.batch.reconciliation;

import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.reconforge.matching.domain.MatchingDecision;
import com.reconforge.matching.domain.MatchingExplanation;
import com.reconforge.matching.domain.MatchingResultStatus;
import com.reconforge.reconciliation.infrastructure.ReconciliationResultRepository;
import java.math.BigDecimal;
import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentMatchers;
import org.mockito.Mockito;
import org.springframework.batch.item.Chunk;

class ReconciliationResultWriterTest {
  @Test
  void doesNotWriteAnExistingResultAgainAfterRestart() {
    ReconciliationResultRepository repository = Mockito.mock(ReconciliationResultRepository.class);
    UUID jobId = UUID.randomUUID();
    ReconciliationEnvelope envelope = envelope();
    when(repository.existsByReconciliationJobIdAndResultKey(
            ArgumentMatchers.eq(jobId), ArgumentMatchers.anyString()))
        .thenReturn(true);
    ReconciliationResultWriter writer =
        new ReconciliationResultWriter(jobId, repository, new ObjectMapper(), envelopes -> {});
    writer.write(new Chunk<>(List.of(envelope)));
    verify(repository, never()).saveAll(ArgumentMatchers.anyList());
  }

  @Test
  void writesNewResultsOnlyAfterFailureInjectorPermitsTheChunk() {
    ReconciliationResultRepository repository = Mockito.mock(ReconciliationResultRepository.class);
    UUID jobId = UUID.randomUUID();
    ReconciliationWriteFailureInjector injector =
        Mockito.mock(ReconciliationWriteFailureInjector.class);
    ReconciliationResultWriter writer =
        new ReconciliationResultWriter(jobId, repository, new ObjectMapper(), injector);
    writer.write(new Chunk<>(List.of(envelope())));
    verify(injector).beforeWrite(ArgumentMatchers.anyList());
    verify(repository).saveAll(ArgumentMatchers.anyList());
  }

  private ReconciliationEnvelope envelope() {
    MatchingDecision decision =
        new MatchingDecision(
            MatchingResultStatus.MATCHED,
            UUID.randomUUID(),
            UUID.randomUUID(),
            new BigDecimal("100.00"),
            new MatchingExplanation("EXACT_ONE_TO_ONE", List.of(), "Synthetic"));
    return new ReconciliationEnvelope(decision, BigDecimal.ZERO.setScale(4));
  }
}
