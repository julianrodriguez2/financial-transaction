package com.reconforge.importing.application;

public class UploadTooLargeException extends UploadRejectedException {

  public UploadTooLargeException() {
    super("UPLOAD_TOO_LARGE", "The uploaded file exceeds the configured size limit.");
  }
}
