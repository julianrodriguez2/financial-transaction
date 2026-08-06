package com.reconforge.reconciliation.application;

import java.util.UUID;

public class ReconciliationResultNotFoundException extends RuntimeException {

  public ReconciliationResultNotFoundException(UUID id) {
    super("Reconciliation result " + id + " does not exist.");
  }
}
