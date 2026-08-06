package com.reconforge.config;

import com.reconforge.reconciliation.domain.ReconciliationJobStatus;
import com.reconforge.reconciliation.infrastructure.ReconciliationJobRepository;
import io.micrometer.core.instrument.Gauge;
import io.micrometer.core.instrument.MeterRegistry;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

@Configuration
public class BatchMetricsConfiguration {

  @Bean
  Gauge runningReconciliationJobsGauge(
      MeterRegistry registry, ReconciliationJobRepository reconciliationJobs) {
    return Gauge.builder(
            "reconforge.batch.reconciliation.running",
            reconciliationJobs,
            repository -> repository.countByStatus(ReconciliationJobStatus.RUNNING))
        .description("Number of reconciliation jobs currently running")
        .register(registry);
  }

  @Bean
  Gauge failedReconciliationJobsGauge(
      MeterRegistry registry, ReconciliationJobRepository reconciliationJobs) {
    return Gauge.builder(
            "reconforge.batch.reconciliation.failed",
            reconciliationJobs,
            repository -> repository.countByStatus(ReconciliationJobStatus.FAILED))
        .description("Number of reconciliation jobs currently failed")
        .register(registry);
  }
}
