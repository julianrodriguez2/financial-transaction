package com.reconforge.batch.importing;

import com.reconforge.importing.domain.SourceType;
import com.reconforge.importing.infrastructure.ImportBatchRepository;
import com.reconforge.storage.FileStorage;
import com.reconforge.transaction.domain.Transaction;
import com.reconforge.transaction.infrastructure.TransactionRepository;
import java.util.UUID;
import org.springframework.batch.core.Job;
import org.springframework.batch.core.Step;
import org.springframework.batch.core.configuration.annotation.JobScope;
import org.springframework.batch.core.configuration.annotation.StepScope;
import org.springframework.batch.core.job.builder.JobBuilder;
import org.springframework.batch.core.repository.JobRepository;
import org.springframework.batch.core.step.builder.StepBuilder;
import org.springframework.batch.item.ItemProcessor;
import org.springframework.batch.item.ItemStreamReader;
import org.springframework.batch.item.ItemWriter;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.transaction.PlatformTransactionManager;

@Configuration
public class ImportBatchConfiguration {

  @Bean
  Job importCsvJob(
      JobRepository jobRepository, Step importCsvStep, ImportJobLifecycleService lifecycleService) {
    return new JobBuilder("importCsvJob", jobRepository)
        .listener(new ImportJobExecutionListener(lifecycleService))
        .start(importCsvStep)
        .build();
  }

  @Bean
  @JobScope
  Step importCsvStep(
      JobRepository jobRepository,
      PlatformTransactionManager transactionManager,
      ItemStreamReader<RawCsvTransaction> importCsvReader,
      ItemProcessor<RawCsvTransaction, Transaction> importTransactionProcessor,
      ItemWriter<Transaction> importTransactionWriter,
      ImportBatchProperties properties,
      ImportRowErrorService importRowErrorService,
      @Value("#{jobParameters['importBatchId']}") String importBatchId) {
    UUID batchId = UUID.fromString(importBatchId);
    return new StepBuilder("importCsvStep", jobRepository)
        .<RawCsvTransaction, Transaction>chunk(properties.chunkSize(), transactionManager)
        .reader(importCsvReader)
        .processor(importTransactionProcessor)
        .writer(importTransactionWriter)
        .faultTolerant()
        .skip(RowValidationException.class)
        .skipLimit(properties.skipLimit())
        .retry(TemporaryImportException.class)
        .retryLimit(properties.retryLimit())
        .listener(new ImportRowSkipListener(batchId, importRowErrorService))
        .build();
  }

  @Bean
  @StepScope
  ItemStreamReader<RawCsvTransaction> importCsvReader(
      FileStorage fileStorage,
      @Value("#{jobParameters['storageKey']}") String storageKey,
      @Value("#{jobParameters['charset']}") String charset) {
    return new CsvTransactionItemReader(fileStorage, storageKey, charset);
  }

  @Bean
  @StepScope
  ItemProcessor<RawCsvTransaction, Transaction> importTransactionProcessor(
      TransactionNormalizer normalizer,
      @Value("#{jobParameters['importBatchId']}") String importBatchId,
      @Value("#{jobParameters['sourceType']}") String sourceType) {
    return new TransactionItemProcessor(
        UUID.fromString(importBatchId), SourceType.valueOf(sourceType), normalizer);
  }

  @Bean
  @StepScope
  ItemWriter<Transaction> importTransactionWriter(
      TransactionRepository transactionRepository,
      ImportBatchRepository importBatchRepository,
      ImportWriteFailureInjector failureInjector,
      @Value("#{jobParameters['importBatchId']}") String importBatchId) {
    return new ImportTransactionWriter(
        UUID.fromString(importBatchId),
        transactionRepository,
        importBatchRepository,
        failureInjector);
  }
}
