package com.reconforge.batch.reconciliation;

import java.util.List;
import org.springframework.stereotype.Component;

@Component
public class NoOpReconciliationWriteFailureInjector implements ReconciliationWriteFailureInjector {
  @Override
  public void beforeWrite(List<? extends ReconciliationEnvelope> envelopes) {}
}
