package com.reconforge.batch.reconciliation;

import java.util.UUID;
import org.springframework.batch.core.ChunkListener;
import org.springframework.batch.core.scope.context.ChunkContext;

public class ReconciliationProgressListener implements ChunkListener {
  private final UUID reconciliationJobId;
  private final ReconciliationJobLifecycleService lifecycle;

  public ReconciliationProgressListener(
      UUID reconciliationJobId, ReconciliationJobLifecycleService lifecycle) {
    this.reconciliationJobId = reconciliationJobId;
    this.lifecycle = lifecycle;
  }

  @Override
  public void afterChunk(ChunkContext context) {
    lifecycle.updateProgress(
        reconciliationJobId, context.getStepContext().getStepExecution().getWriteCount());
  }
}
