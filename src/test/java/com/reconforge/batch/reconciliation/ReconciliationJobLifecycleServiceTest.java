package com.reconforge.batch.reconciliation;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.reconforge.audit.application.AuditService;
import com.reconforge.audit.domain.AuditEventType;
import com.reconforge.matching.domain.MatchingResultStatus;
import com.reconforge.reconciliation.domain.ReconciliationJob;
import com.reconforge.reconciliation.domain.ReconciliationResult;
import com.reconforge.reconciliation.infrastructure.ReconciliationJobRepository;
import com.reconforge.reconciliation.infrastructure.ReconciliationResultRepository;
import java.math.BigDecimal;
import java.util.Arrays;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.batch.core.BatchStatus;

class ReconciliationJobLifecycleServiceTest {

  @Test
  void aggregatesEveryReconciliationClassificationAndMonetaryDifference() {
    UUID jobId = UUID.randomUUID();
    ReconciliationJob job = mock(ReconciliationJob.class);
    ReconciliationJobRepository jobs = mock(ReconciliationJobRepository.class);
    ReconciliationResultRepository results = mock(ReconciliationResultRepository.class);
    AuditService audit = mock(AuditService.class);
    when(jobs.findByIdForUpdate(jobId)).thenReturn(Optional.of(job));
    when(results.findAllByReconciliationJobId(jobId))
        .thenReturn(
            Arrays.stream(MatchingResultStatus.values())
                .map(status -> result(jobId, status))
                .toList());

    new ReconciliationJobLifecycleService(jobs, results, audit)
        .complete(jobId, UUID.randomUUID(), BatchStatus.COMPLETED);

    ArgumentCaptor<ReconciliationJob.Statistics> statistics =
        ArgumentCaptor.forClass(ReconciliationJob.Statistics.class);
    verify(job).complete(statistics.capture());
    assertThat(statistics.getValue().totalResults()).isEqualTo(7);
    assertThat(statistics.getValue().matchedResults()).isEqualTo(1);
    assertThat(statistics.getValue().probableResults()).isEqualTo(1);
    assertThat(statistics.getValue().unmatchedInternalResults()).isEqualTo(1);
    assertThat(statistics.getValue().unmatchedExternalResults()).isEqualTo(1);
    assertThat(statistics.getValue().duplicateResults()).isEqualTo(1);
    assertThat(statistics.getValue().invalidResults()).isEqualTo(1);
    assertThat(statistics.getValue().totalMonetaryDifference()).isEqualByComparingTo("7.0000");
    verify(audit).record(any(AuditEventType.class), any(), any(), any(), any());
  }

  @Test
  void marksTheDurableJobFailedWhenBatchFails() {
    UUID jobId = UUID.randomUUID();
    ReconciliationJob job = mock(ReconciliationJob.class);
    ReconciliationJobRepository jobs = mock(ReconciliationJobRepository.class);
    when(jobs.findByIdForUpdate(jobId)).thenReturn(Optional.of(job));

    new ReconciliationJobLifecycleService(jobs, mock(ReconciliationResultRepository.class), mock(AuditService.class))
        .complete(jobId, UUID.randomUUID(), BatchStatus.FAILED);

    verify(job).fail();
  }

  private ReconciliationResult result(UUID jobId, MatchingResultStatus status) {
    return new ReconciliationResult(
        jobId,
        UUID.randomUUID(),
        UUID.randomUUID(),
        status,
        new BigDecimal("100.00"),
        new ObjectMapper().createObjectNode(),
        new BigDecimal("1.0000"),
        "a".repeat(64));
  }
}
