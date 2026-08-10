package com.reconforge.importing.application;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.nio.charset.StandardCharsets;
import java.util.List;
import org.junit.jupiter.api.Test;
import org.springframework.util.unit.DataSize;

class FilenamePolicyTest {

  private final FilenamePolicy filenamePolicy =
      new FilenamePolicy(
          new ImportUploadProperties(
              List.of(".csv"), DataSize.ofMegabytes(1), 10, StandardCharsets.UTF_8));

  @Test
  void acceptsCsvFilenameAndReturnsNormalizedExtension() {
    assertThat(filenamePolicy.validate("transactions.CSV")).isEqualTo(".csv");
  }

  @Test
  void rejectsTraversalSeparatorsAndUnsupportedExtensions() {
    assertThatThrownBy(() -> filenamePolicy.validate("../transactions.csv"))
        .isInstanceOf(UploadRejectedException.class)
        .hasMessage("The upload filename is unsafe.");
    assertThatThrownBy(() -> filenamePolicy.validate("folder\\transactions.csv"))
        .isInstanceOf(UploadRejectedException.class);
    assertThatThrownBy(() -> filenamePolicy.validate("transactions.pdf"))
        .isInstanceOf(UploadRejectedException.class)
        .hasMessage("Only configured CSV file extensions are accepted.");
  }
}
