package com.reconforge.batch.importing;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.math.BigDecimal;
import java.util.Map;
import org.junit.jupiter.api.Test;

class TransactionNormalizerTest {

  private final TransactionNormalizer normalizer = new TransactionNormalizer();

  @Test
  void normalizesMoneyCurrencyAndReferenceWithoutFloatingPoint() {
    TransactionNormalizer.NormalizedTransaction normalized =
        normalizer.normalize(
            row(
                "externalTransactionId",
                " EXT-1 ",
                "transactionDate",
                "2026-08-05",
                "amount",
                "10.5",
                "currency",
                "usd",
                "description",
                "Synthetic row",
                "reference",
                "  merchant   100  "));

    assertThat(normalized.amount()).isEqualByComparingTo(new BigDecimal("10.5000"));
    assertThat(normalized.currency()).isEqualTo("USD");
    assertThat(normalized.normalizedReference()).isEqualTo("MERCHANT 100");
    assertThat(normalized.duplicateFingerprint()).hasSize(64);
  }

  @Test
  void rejectsInvalidDateAmountCurrencyAndRequiredReference() {
    assertThatThrownBy(() -> normalizer.normalize(completeRow("reference", "")))
        .isInstanceOf(RowValidationException.class)
        .extracting("code")
        .isEqualTo("MISSING_REFERENCE");

    assertThatThrownBy(
            () ->
                normalizer.normalize(
                    completeRow(
                        "transactionDate",
                        "not-a-date",
                        "amount",
                        "10.00",
                        "currency",
                        "USD",
                        "reference",
                        "ref")))
        .isInstanceOf(RowValidationException.class)
        .extracting("code")
        .isEqualTo("INVALID_DATE");
    assertThatThrownBy(
            () ->
                normalizer.normalize(
                    completeRow("amount", "10.00001", "currency", "USD", "reference", "ref")))
        .isInstanceOf(RowValidationException.class)
        .extracting("code")
        .isEqualTo("INVALID_AMOUNT");
    assertThatThrownBy(
            () ->
                normalizer.normalize(
                    completeRow("amount", "10.00", "currency", "ZZZ", "reference", "ref")))
        .isInstanceOf(RowValidationException.class)
        .extracting("code")
        .isEqualTo("INVALID_CURRENCY");
  }

  private RawCsvTransaction completeRow(String... overrides) {
    Map<String, String> values =
        new java.util.HashMap<>(
            Map.of(
                "externalTransactionId", "ID-1",
                "transactionDate", "2026-08-05",
                "amount", "10.00",
                "currency", "USD",
                "description", "Synthetic",
                "reference", "REF-1"));
    for (int index = 0; index < overrides.length; index += 2) {
      values.put(overrides[index], overrides[index + 1]);
    }
    return new RawCsvTransaction(2, values);
  }

  private RawCsvTransaction row(String... values) {
    Map<String, String> map = new java.util.HashMap<>();
    for (int index = 0; index < values.length; index += 2) {
      map.put(values[index], values[index + 1]);
    }
    return new RawCsvTransaction(2, map);
  }
}
