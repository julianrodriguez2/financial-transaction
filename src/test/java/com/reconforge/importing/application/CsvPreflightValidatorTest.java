package com.reconforge.importing.application;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.reconforge.importing.domain.ColumnMapping;
import com.reconforge.importing.domain.SourceType;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.springframework.util.unit.DataSize;

class CsvPreflightValidatorTest {

  private final CsvPreflightValidator validator =
      new CsvPreflightValidator(
          new ImportUploadProperties(
              List.of(".csv"), DataSize.ofMegabytes(1), 2, StandardCharsets.UTF_8));
  private final ObjectMapper objectMapper = new ObjectMapper();

  @TempDir Path temporaryDirectory;

  @Test
  void validatesHeadersAndCountsRowsWithoutImportingTransactions() throws Exception {
    Path csv = temporaryDirectory.resolve("valid.csv");
    Files.writeString(csv, "id,amount\nfirst,10\nsecond,20\n", StandardCharsets.UTF_8);

    CsvPreflightValidator.PreflightResult result = validator.validate(csv, mapping("id", "amount"));

    assertThat(result.rowCount()).isEqualTo(2);
    assertThat(result.charset()).isEqualTo("UTF-8");
  }

  @Test
  void rejectsMissingMappingHeadersAndExcessiveRows() throws Exception {
    Path missingHeader = temporaryDirectory.resolve("missing.csv");
    Files.writeString(missingHeader, "id\nfirst\n", StandardCharsets.UTF_8);
    assertThatThrownBy(() -> validator.validate(missingHeader, mapping("id", "amount")))
        .isInstanceOf(UploadRejectedException.class)
        .hasMessage("The CSV headers do not satisfy the selected column mapping.");

    Path tooManyRows = temporaryDirectory.resolve("too-many.csv");
    Files.writeString(tooManyRows, "id\nfirst\nsecond\nthird\n", StandardCharsets.UTF_8);
    assertThatThrownBy(() -> validator.validate(tooManyRows, mapping("id")))
        .isInstanceOf(UploadRejectedException.class)
        .hasMessage("The CSV file exceeds the configured row limit.");
  }

  private ColumnMapping mapping(String... headers) {
    return new ColumnMapping(
        UUID.randomUUID(),
        "test-mapping",
        SourceType.INTERNAL,
        1,
        objectMapper.valueToTree(List.of(headers)));
  }
}
