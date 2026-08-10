package com.reconforge.batch.importing;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.time.LocalDate;
import java.time.format.DateTimeParseException;
import java.util.Currency;
import java.util.Locale;
import org.springframework.stereotype.Component;

@Component
public class TransactionNormalizer {

  public NormalizedTransaction normalize(RawCsvTransaction row) {
    String externalTransactionId = required(row, "externalTransactionId", 255);
    LocalDate transactionDate = parseDate(row);
    BigDecimal amount = parseAmount(row);
    String currency = parseCurrency(row);
    String description = required(row, "description", 1000);
    String reference = required(row, "reference", 255);
    String normalizedReference = normalizeReference(reference);
    return new NormalizedTransaction(
        externalTransactionId,
        transactionDate,
        amount,
        currency,
        description,
        reference,
        normalizedReference,
        fingerprint(externalTransactionId, transactionDate, amount, currency, normalizedReference));
  }

  private String required(RawCsvTransaction row, String field, int maximumLength) {
    String value = row.value(field);
    String normalized = value == null ? "" : value.trim();
    if (normalized.isEmpty()) {
      throw new RowValidationException(
          row.sourceRowNumber(),
          "MISSING_" + field.toUpperCase(Locale.ROOT),
          "A required CSV field is blank.");
    }
    if (normalized.length() > maximumLength) {
      throw new RowValidationException(
          row.sourceRowNumber(), "FIELD_TOO_LONG", "A CSV field exceeds its supported length.");
    }
    return normalized;
  }

  private LocalDate parseDate(RawCsvTransaction row) {
    try {
      return LocalDate.parse(required(row, "transactionDate", 32));
    } catch (DateTimeParseException exception) {
      throw new RowValidationException(
          row.sourceRowNumber(), "INVALID_DATE", "The transaction date must use ISO-8601 format.");
    }
  }

  private BigDecimal parseAmount(RawCsvTransaction row) {
    try {
      BigDecimal value = new BigDecimal(required(row, "amount", 64));
      if (value.abs().compareTo(new BigDecimal("100000000000000.0000")) >= 0) {
        throw new ArithmeticException("Amount out of range");
      }
      return value.setScale(4, RoundingMode.UNNECESSARY);
    } catch (NumberFormatException | ArithmeticException exception) {
      throw new RowValidationException(
          row.sourceRowNumber(),
          "INVALID_AMOUNT",
          "The amount must be a decimal with no more than four fractional digits.");
    }
  }

  private String parseCurrency(RawCsvTransaction row) {
    String currency = required(row, "currency", 3).toUpperCase(Locale.ROOT);
    try {
      Currency.getInstance(currency);
      return currency;
    } catch (IllegalArgumentException exception) {
      throw new RowValidationException(
          row.sourceRowNumber(), "INVALID_CURRENCY", "The currency must be an ISO-4217 code.");
    }
  }

  private String normalizeReference(String reference) {
    return reference.trim().replaceAll("\\s+", " ").toUpperCase(Locale.ROOT);
  }

  private String fingerprint(
      String externalTransactionId,
      LocalDate transactionDate,
      BigDecimal amount,
      String currency,
      String normalizedReference) {
    String canonical =
        String.join(
            "|",
            externalTransactionId,
            transactionDate.toString(),
            amount.toPlainString(),
            currency,
            normalizedReference);
    try {
      return java.util.HexFormat.of()
          .formatHex(
              MessageDigest.getInstance("SHA-256")
                  .digest(canonical.getBytes(StandardCharsets.UTF_8)));
    } catch (NoSuchAlgorithmException exception) {
      throw new IllegalStateException("SHA-256 is unavailable.", exception);
    }
  }

  public record NormalizedTransaction(
      String externalTransactionId,
      LocalDate transactionDate,
      BigDecimal amount,
      String currency,
      String description,
      String reference,
      String normalizedReference,
      String duplicateFingerprint) {}
}
