package com.reconforge.batch.importing;

public class RowValidationException extends RuntimeException {

  private final long sourceRowNumber;
  private final String code;

  public RowValidationException(long sourceRowNumber, String code, String safeMessage) {
    super(safeMessage);
    this.sourceRowNumber = sourceRowNumber;
    this.code = code;
  }

  public long getSourceRowNumber() {
    return sourceRowNumber;
  }

  public String getCode() {
    return code;
  }
}
