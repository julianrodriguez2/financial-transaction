package com.reconforge.batch.reconciliation;

import java.util.UUID;
import org.springframework.batch.core.JobExecution;
import org.springframework.batch.core.JobExecutionListener;

public class ReconciliationExecutionListener implements JobExecutionListener {

  private final ReconciliationJobLifecycleService lifecycle;

  public ReconciliationExecutionListener(ReconciliationJobLifecycleService lifecycle) {
    this.lifecycle = lifecycle;
  }

  @Override
  public void afterJob(JobExecution execution) {
    lifecycle.complete(
        UUID.fromString(execution.getJobParameters().getString("reconciliationJobId")),
        UUID.fromString(execution.getJobParameters().getString("actorId")),
        execution.getStatus());
  }
}
