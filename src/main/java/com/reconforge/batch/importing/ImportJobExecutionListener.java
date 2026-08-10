package com.reconforge.batch.importing;

import java.util.UUID;
import org.springframework.batch.core.JobExecution;
import org.springframework.batch.core.JobExecutionListener;

public class ImportJobExecutionListener implements JobExecutionListener {

  private final ImportJobLifecycleService lifecycleService;

  public ImportJobExecutionListener(ImportJobLifecycleService lifecycleService) {
    this.lifecycleService = lifecycleService;
  }

  @Override
  public void afterJob(JobExecution jobExecution) {
    UUID importBatchId =
        UUID.fromString(jobExecution.getJobParameters().getString("importBatchId"));
    UUID actorId = UUID.fromString(jobExecution.getJobParameters().getString("actorId"));
    lifecycleService.complete(importBatchId, actorId, jobExecution.getStatus());
  }
}
