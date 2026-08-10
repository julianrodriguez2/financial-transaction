package com.reconforge.importing.application;

import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.NotNull;
import java.nio.charset.Charset;
import java.util.List;
import java.util.Locale;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.util.unit.DataSize;
import org.springframework.validation.annotation.Validated;

@ConfigurationProperties(prefix = "reconforge.import-upload")
@Validated
public record ImportUploadProperties(
    @NotEmpty List<String> allowedExtensions,
    @NotNull DataSize maximumBytes,
    @Min(1) int maximumRows,
    @NotNull Charset acceptedCharset) {

  public ImportUploadProperties {
    allowedExtensions =
        allowedExtensions.stream().map(value -> value.toLowerCase(Locale.ROOT)).toList();
  }
}
