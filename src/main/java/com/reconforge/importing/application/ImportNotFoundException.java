package com.reconforge.importing.application;

import java.util.UUID;

public class ImportNotFoundException extends RuntimeException {

  public ImportNotFoundException(UUID importId) {
    super("Import batch " + importId + " was not found.");
  }
}
