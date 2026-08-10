package com.reconforge.importing.application;

import java.util.Locale;
import org.springframework.stereotype.Component;

@Component
public class FilenamePolicy {

  private final ImportUploadProperties properties;

  public FilenamePolicy(ImportUploadProperties properties) {
    this.properties = properties;
  }

  public String validate(String originalFilename) {
    if (originalFilename == null || originalFilename.isBlank()) {
      throw new UploadRejectedException("MISSING_FILENAME", "An upload filename is required.");
    }
    if (originalFilename.length() > 255
        || originalFilename.contains("/")
        || originalFilename.contains("\\")
        || originalFilename.contains("..")
        || originalFilename.chars().anyMatch(Character::isISOControl)) {
      throw new UploadRejectedException("UNSAFE_FILENAME", "The upload filename is unsafe.");
    }
    String extension = extensionOf(originalFilename);
    if (!properties.allowedExtensions().contains(extension)) {
      throw new UploadRejectedException(
          "UNSUPPORTED_FILE_TYPE", "Only configured CSV file extensions are accepted.");
    }
    return extension;
  }

  private String extensionOf(String filename) {
    int lastDot = filename.lastIndexOf('.');
    return lastDot < 1 ? "" : filename.substring(lastDot).toLowerCase(Locale.ROOT);
  }
}
