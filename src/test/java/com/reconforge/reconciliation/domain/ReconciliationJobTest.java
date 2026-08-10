package com.reconforge.reconciliation.domain;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.math.BigDecimal;
import java.util.UUID;
import org.junit.jupiter.api.Test;

class ReconciliationJobTest {
  @Test
  void completesWithAccurateDurableStatisticsAndDoesNotAllowCompletedRestart() {
    ReconciliationJob job =
        new ReconciliationJob(UUID.randomUUID(), UUID.randomUUID(), UUID.randomUUID(), 1);
    job.begin(false);
    job.complete(new ReconciliationJob.Statistics(6, 1, 1, 1, 1, 1, 1, new BigDecimal("12.3400")));
    assertThat(job.getStatus()).isEqualTo(ReconciliationJobStatus.COMPLETED);
    assertThat(job.getProcessedResults()).isEqualTo(6);
    assertThat(job.getTotalResults()).isEqualTo(6);
    assertThat(job.getTotalMonetaryDifference()).isEqualByComparingTo("12.3400");
    assertThatThrownBy(() -> job.begin(true)).isInstanceOf(IllegalStateException.class);
  }

  @Test
  void failedJobCanRestartTheSameRun() {
    ReconciliationJob job =
        new ReconciliationJob(UUID.randomUUID(), UUID.randomUUID(), UUID.randomUUID(), 1);
    job.begin(false);
    job.fail();
    job.begin(true);
    assertThat(job.getStatus()).isEqualTo(ReconciliationJobStatus.RUNNING);
  }
}
