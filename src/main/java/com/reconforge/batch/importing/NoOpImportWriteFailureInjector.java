package com.reconforge.batch.importing;

import com.reconforge.transaction.domain.Transaction;
import java.util.List;
import org.springframework.stereotype.Component;

@Component
public class NoOpImportWriteFailureInjector implements ImportWriteFailureInjector {

  @Override
  public void beforeWrite(List<? extends Transaction> transactions) {
    // Deliberately empty. Tests replace this bean to exercise retry/restart semantics.
  }
}
