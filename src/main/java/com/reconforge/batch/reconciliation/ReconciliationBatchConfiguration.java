package com.reconforge.batch.reconciliation;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.reconforge.batch.importing.TemporaryImportException;
import com.reconforge.matching.application.DeterministicMatchingEngine;
import com.reconforge.matching.infrastructure.MatchingRuleSnapshotRepository;
import com.reconforge.reconciliation.infrastructure.ReconciliationJobRepository;
import com.reconforge.reconciliation.infrastructure.ReconciliationResultRepository;
import com.reconforge.transaction.infrastructure.TransactionRepository;
import java.util.UUID;
import org.springframework.batch.core.Job;
import org.springframework.batch.core.Step;
import org.springframework.batch.core.configuration.annotation.JobScope;
import org.springframework.batch.core.configuration.annotation.StepScope;
import org.springframework.batch.core.job.builder.JobBuilder;
import org.springframework.batch.core.repository.JobRepository;
import org.springframework.batch.core.step.builder.StepBuilder;
import org.springframework.batch.item.ItemStreamReader;
import org.springframework.batch.item.ItemWriter;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.transaction.PlatformTransactionManager;

@Configuration
public class ReconciliationBatchConfiguration {

  @Bean
  Job reconciliationJob(
      JobRepository repository,
      Step reconciliationStep,
      ReconciliationJobLifecycleService lifecycle) {
    return new JobBuilder("reconciliationJob", repository)
        .listener(new ReconciliationExecutionListener(lifecycle))
        .start(reconciliationStep)
        .build();
  }

  @Bean
  @JobScope
  Step reconciliationStep(
      JobRepository repository,
      PlatformTransactionManager transactionManager,
      ItemStreamReader<ReconciliationEnvelope> reconciliationReader,
      ItemWriter<ReconciliationEnvelope> reconciliationWriter,
      ReconciliationBatchProperties properties,
      ReconciliationJobLifecycleService lifecycle,
      @Value("#{jobParameters['reconciliationJobId']}") String jobId) {
    return new StepBuilder("reconciliationStep", repository)
        .<ReconciliationEnvelope, ReconciliationEnvelope>chunk(
            properties.chunkSize(), transactionManager)
        .reader(reconciliationReader)
        .writer(reconciliationWriter)
        .listener(new ReconciliationProgressListener(UUID.fromString(jobId), lifecycle))
        .faultTolerant()
        .retry(TemporaryImportException.class)
        .retryLimit(properties.retryLimit())
        .build();
  }

  @Bean
  @StepScope
  ItemStreamReader<ReconciliationEnvelope> reconciliationReader(
      ReconciliationJobRepository jobs,
      TransactionRepository transactions,
      MatchingRuleSnapshotRepository snapshots,
      DeterministicMatchingEngine engine,
      ObjectMapper mapper,
      @Value("#{jobParameters['reconciliationJobId']}") String jobId) {
    return new ReconciliationDecisionReader(
        UUID.fromString(jobId), jobs, transactions, snapshots, engine, mapper);
  }

  @Bean
  @StepScope
  ItemWriter<ReconciliationEnvelope> reconciliationWriter(
      ReconciliationResultRepository results,
      ObjectMapper mapper,
      ReconciliationWriteFailureInjector injector,
      @Value("#{jobParameters['reconciliationJobId']}") String jobId) {
    return new ReconciliationResultWriter(UUID.fromString(jobId), results, mapper, injector);
  }
}
