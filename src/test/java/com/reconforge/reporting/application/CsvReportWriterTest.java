package com.reconforge.reporting.application;

import static org.assertj.core.api.Assertions.assertThat;

import java.io.StringWriter;
import java.util.List;
import org.junit.jupiter.api.Test;

class CsvReportWriterTest {

  private final CsvReportWriter writer = new CsvReportWriter();

  @Test
  void writesRfc4180EscapedRowsAndFormulaSafeCells() throws Exception {
    StringWriter output = new StringWriter();

    writer.writeRow(output, List.of("plain", "=SUM(A1:A2)", "a,b", "say \"hello\"", "line\nnext"));

    assertThat(output.toString())
        .isEqualTo("\"plain\",\"'=SUM(A1:A2)\",\"a,b\",\"say \"\"hello\"\"\",\"line\nnext\"\r\n");
  }

  @Test
  void protectsEverySpreadsheetFormulaPrefix() {
    assertThat(List.of("=1", "+1", "-1", "@cmd"))
        .allSatisfy(value -> assertThat(writer.escape(value)).startsWith("\"'"));
  }
}
