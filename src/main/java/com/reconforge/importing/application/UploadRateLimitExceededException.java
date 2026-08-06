package com.reconforge.importing.application;

public class UploadRateLimitExceededException extends RuntimeException {

  public UploadRateLimitExceededException() {
    super("Too many upload requests. Try again later.");
  }
}
