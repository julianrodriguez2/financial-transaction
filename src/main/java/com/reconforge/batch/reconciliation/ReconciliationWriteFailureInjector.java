package com.reconforge.batch.reconciliation;

import java.util.List;

public interface ReconciliationWriteFailureInjector {

  void beforeWrite(List<? extends ReconciliationEnvelope> envelopes);
}
