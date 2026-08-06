package com.reconforge.batch.importing;

import java.util.UUID;
import org.springframework.batch.core.SkipListener;

public class ImportRowSkipListener implements SkipListener<RawCsvTransaction, Object> {

  private final UUID importBatchId;
  private final ImportRowErrorService errorService;

  public ImportRowSkipListener(UUID importBatchId, ImportRowErrorService errorService) {
    this.importBatchId = importBatchId;
    this.errorService = errorService;
  }

  @Override
  public void onSkipInRead(Throwable throwable) {
    // CSV structure and required headers are preflight-validated before this job is launched.
  }

  @Override
  public void onSkipInWrite(Object item, Throwable throwable) {
    // Write failures are retried or fail the job; they are never treated as malformed source rows.
  }

  @Override
  public void onSkipInProcess(RawCsvTransaction item, Throwable throwable) {
    if (throwable instanceof RowValidationException validationException) {
      errorService.record(importBatchId, validationException);
    }
  }
}
