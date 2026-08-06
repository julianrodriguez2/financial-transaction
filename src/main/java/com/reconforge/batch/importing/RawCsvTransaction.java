package com.reconforge.batch.importing;

import java.util.Map;

public record RawCsvTransaction(long sourceRowNumber, Map<String, String> values) {

  public String value(String name) {
    return values.get(name);
  }
}
