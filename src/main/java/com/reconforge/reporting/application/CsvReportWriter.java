package com.reconforge.reporting.application;

import java.io.IOException;
import java.io.Writer;
import java.util.List;
import org.springframework.stereotype.Component;

@Component
public class CsvReportWriter {

  public void writeRow(Writer writer, List<?> values) throws IOException {
    for (int index = 0; index < values.size(); index++) {
      if (index > 0) {
        writer.write(',');
      }
      writer.write(escape(values.get(index)));
    }
    writer.write("\r\n");
  }

  String escape(Object value) {
    String cell = value == null ? "" : value.toString();
    if (!cell.isEmpty() && "=+-@".indexOf(cell.charAt(0)) >= 0) {
      cell = "'" + cell;
    }
    return '"' + cell.replace("\"", "\"\"") + '"';
  }
}
