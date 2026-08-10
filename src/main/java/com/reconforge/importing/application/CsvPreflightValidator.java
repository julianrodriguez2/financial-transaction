package com.reconforge.importing.application;

import com.reconforge.importing.domain.ColumnMapping;
import java.io.IOException;
import java.io.InputStreamReader;
import java.io.Reader;
import java.nio.charset.Charset;
import java.nio.charset.CodingErrorAction;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.LinkedHashSet;
import java.util.Set;
import org.apache.commons.csv.CSVFormat;
import org.apache.commons.csv.CSVParser;
import org.apache.commons.csv.CSVRecord;
import org.springframework.stereotype.Component;

@Component
public class CsvPreflightValidator {

  private final ImportUploadProperties properties;

  public CsvPreflightValidator(ImportUploadProperties properties) {
    this.properties = properties;
  }

  public PreflightResult validate(Path stagedFile, ColumnMapping mapping) {
    Charset charset = properties.acceptedCharset();
    try (Reader reader =
            new InputStreamReader(
                Files.newInputStream(stagedFile),
                charset
                    .newDecoder()
                    .onMalformedInput(CodingErrorAction.REPORT)
                    .onUnmappableCharacter(CodingErrorAction.REPORT));
        CSVParser parser =
            CSVFormat.RFC4180
                .builder()
                .setHeader()
                .setSkipHeaderRecord(true)
                .setAllowMissingColumnNames(false)
                .build()
                .parse(reader)) {
      Set<String> suppliedHeaders = new LinkedHashSet<>(parser.getHeaderMap().keySet());
      if (suppliedHeaders.isEmpty()) {
        throw new UploadRejectedException(
            "MISSING_HEADERS", "The CSV file must include a header row.");
      }
      Set<String> missingHeaders = new LinkedHashSet<>(mapping.requiredHeaders());
      missingHeaders.removeAll(suppliedHeaders);
      if (!missingHeaders.isEmpty()) {
        throw new UploadRejectedException(
            "MAPPING_HEADERS_MISSING",
            "The CSV headers do not satisfy the selected column mapping.");
      }

      long rowCount = 0;
      for (CSVRecord ignored : parser) {
        rowCount++;
        if (rowCount > properties.maximumRows()) {
          throw new UploadRejectedException(
              "ROW_LIMIT_EXCEEDED", "The CSV file exceeds the configured row limit.");
        }
      }
      return new PreflightResult(rowCount, charset.name());
    } catch (UploadRejectedException exception) {
      throw exception;
    } catch (IOException | RuntimeException exception) {
      throw new UploadRejectedException(
          "INVALID_CSV", "The uploaded file is not a valid CSV in the accepted charset.");
    }
  }

  public record PreflightResult(long rowCount, String charset) {}
}
