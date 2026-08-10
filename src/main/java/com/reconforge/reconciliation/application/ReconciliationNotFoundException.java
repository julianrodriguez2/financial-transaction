package com.reconforge.reconciliation.application;

import java.util.UUID;

public class ReconciliationNotFoundException extends RuntimeException {
  public ReconciliationNotFoundException(UUID id) {
    super("Reconciliation job " + id + " does not exist.");
  }
}
