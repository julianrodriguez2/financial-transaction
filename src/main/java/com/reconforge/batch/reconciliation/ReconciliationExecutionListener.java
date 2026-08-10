package com.reconforge.batch.reconciliation;

import java.util.UUID;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.batch.core.JobExecution;
import org.springframework.batch.core.JobExecutionListener;

public class ReconciliationExecutionListener implements JobExecutionListener {

  private static final Logger LOGGER =
      LoggerFactory.getLogger(ReconciliationExecutionListener.class);

  private final ReconciliationJobLifecycleService lifecycle;

  public ReconciliationExecutionListener(ReconciliationJobLifecycleService lifecycle) {
    this.lifecycle = lifecycle;
  }

  @Override
  public void afterJob(JobExecution execution) {
    UUID reconciliationJobId =
        UUID.fromString(execution.getJobParameters().getString("reconciliationJobId"));
    lifecycle.complete(
        reconciliationJobId,
        UUID.fromString(execution.getJobParameters().getString("actorId")),
        execution.getStatus());
    LOGGER
        .atInfo()
        .addKeyValue("event", "reconciliation_batch_finished")
        .addKeyValue("reconciliationJobId", reconciliationJobId)
        .addKeyValue("batchStatus", execution.getStatus())
        .log("Reconciliation batch finished");
  }
}
