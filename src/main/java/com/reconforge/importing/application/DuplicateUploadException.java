package com.reconforge.importing.application;

import com.reconforge.importing.domain.SourceType;
import java.util.UUID;

public class DuplicateUploadException extends RuntimeException {

  private final UUID existingImportId;
  private final SourceType sourceType;
  private final String checksum;

  public DuplicateUploadException(UUID existingImportId, SourceType sourceType, String checksum) {
    super("This file has already been registered for the selected source type.");
    this.existingImportId = existingImportId;
    this.sourceType = sourceType;
    this.checksum = checksum;
  }

  public UUID getExistingImportId() {
    return existingImportId;
  }

  public SourceType getSourceType() {
    return sourceType;
  }

  public String getChecksum() {
    return checksum;
  }
}
