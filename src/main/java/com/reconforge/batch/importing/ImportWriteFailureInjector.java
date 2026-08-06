package com.reconforge.batch.importing;

import com.reconforge.transaction.domain.Transaction;
import java.util.List;

/** Test seam for retry and restart integration tests; the production implementation is a no-op. */
public interface ImportWriteFailureInjector {

  void beforeWrite(List<? extends Transaction> transactions);
}
