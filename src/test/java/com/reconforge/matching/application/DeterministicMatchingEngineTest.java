package com.reconforge.matching.application;

import static org.assertj.core.api.Assertions.assertThat;

import com.reconforge.matching.domain.MatchTransaction;
import com.reconforge.matching.domain.MatchingDecision;
import com.reconforge.matching.domain.MatchingResultStatus;
import com.reconforge.matching.domain.MatchingRuleConfig;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.Test;

class DeterministicMatchingEngineTest {

  private final DeterministicMatchingEngine engine = new DeterministicMatchingEngine();

  @Test
  void exactOneToOneMatchWinsBeforeWeightedMatching() {
    MatchTransaction internal =
        transaction("I-1", "REF-1", "10.0000", "USD", "fingerprint-i", true);
    MatchTransaction external =
        transaction("I-1", "REF-1", "10.0000", "USD", "fingerprint-e", true);

    MatchingDecision decision =
        engine.evaluate(List.of(internal), List.of(external), rule()).getFirst();

    assertThat(decision.status()).isEqualTo(MatchingResultStatus.MATCHED);
    assertThat(decision.confidence()).isEqualByComparingTo("100.00");
    assertThat(decision.explanation().precedence()).isEqualTo("EXACT_ONE_TO_ONE");
  }

  @Test
  void evaluatesToleranceBoundariesAndExplainsWeightedScore() {
    MatchTransaction internal =
        transaction("I-1", "REF-1", "10.0000", "USD", "fingerprint-i", true);
    MatchTransaction external =
        transaction("I-1", "REF-1", "10.2500", "USD", "fingerprint-e", true);

    MatchingDecision decision =
        engine.evaluate(List.of(internal), List.of(external), rule()).getFirst();

    assertThat(decision.status()).isEqualTo(MatchingResultStatus.PROBABLE_MATCH);
    assertThat(decision.confidence()).isEqualByComparingTo("90.00");
    assertThat(decision.explanation().components())
        .extracting(component -> component.criterion())
        .containsExactly("EXTERNAL_ID", "REFERENCE", "AMOUNT", "DATE");
  }

  @Test
  void excludesInvalidRowsRejectsCrossCurrencyAndClassifiesAmbiguousCandidates() {
    MatchTransaction invalid = transaction("BAD", "REF-1", "10.0000", "USD", "invalid", false);
    MatchTransaction internal = transaction("I-1", "REF-1", "10.0000", "USD", "internal", true);
    MatchTransaction usdFirst = transaction("I-1", "REF-1", "10.2500", "USD", "external-1", true);
    MatchTransaction usdSecond = transaction("I-1", "REF-1", "10.2500", "USD", "external-2", true);
    MatchTransaction eur = transaction("I-1", "REF-1", "10.0000", "EUR", "external-eur", true);

    List<MatchingDecision> decisions =
        engine.evaluate(List.of(invalid, internal), List.of(usdFirst, usdSecond, eur), rule());

    assertThat(decisions)
        .extracting(MatchingDecision::status)
        .contains(
            MatchingResultStatus.INVALID,
            MatchingResultStatus.DUPLICATE,
            MatchingResultStatus.UNMATCHED_EXTERNAL);
    assertThat(decisions)
        .filteredOn(decision -> eur.id().equals(decision.externalTransactionId()))
        .singleElement()
        .extracting(MatchingDecision::status)
        .isEqualTo(MatchingResultStatus.UNMATCHED_EXTERNAL);
  }

  @Test
  void excludesRepeatedFingerprintsAsDuplicatesBeforeAnyAutomaticMatch() {
    MatchTransaction duplicateFirst =
        transaction("I-1", "REF-1", "10.0000", "USD", "same-fingerprint", true);
    MatchTransaction duplicateSecond =
        transaction("I-2", "REF-2", "20.0000", "USD", "same-fingerprint", true);
    MatchTransaction external = transaction("I-1", "REF-1", "10.0000", "USD", "external", true);

    assertThat(engine.evaluate(List.of(duplicateFirst, duplicateSecond), List.of(external), rule()))
        .filteredOn(decision -> decision.status() == MatchingResultStatus.DUPLICATE)
        .hasSize(2);
  }

  @Test
  void returnsTheSameOrderedDecisionsForTheSameSnapshotAndInputSet() {
    MatchTransaction first = transaction("A", "REF-A", "1.0000", "USD", "one", true);
    MatchTransaction second = transaction("B", "REF-B", "2.0000", "USD", "two", true);
    MatchTransaction externalFirst = transaction("A", "REF-A", "1.0000", "USD", "three", true);
    MatchTransaction externalSecond = transaction("B", "REF-B", "2.0000", "USD", "four", true);

    List<MatchingDecision> once =
        engine.evaluate(List.of(first, second), List.of(externalSecond, externalFirst), rule());
    List<MatchingDecision> twice =
        engine.evaluate(List.of(second, first), List.of(externalFirst, externalSecond), rule());

    assertThat(once).isEqualTo(twice);
  }

  private MatchingRuleConfig rule() {
    return new MatchingRuleConfig(
        2,
        new BigDecimal("0.5000"),
        new BigDecimal("40.00"),
        new BigDecimal("30.00"),
        new BigDecimal("20.00"),
        new BigDecimal("10.00"),
        new BigDecimal("75.00"));
  }

  private MatchTransaction transaction(
      String externalId,
      String reference,
      String amount,
      String currency,
      String fingerprint,
      boolean valid) {
    return new MatchTransaction(
        UUID.nameUUIDFromBytes(
            (externalId + reference + fingerprint)
                .getBytes(java.nio.charset.StandardCharsets.UTF_8)),
        externalId,
        LocalDate.of(2026, 8, 5),
        new BigDecimal(amount),
        currency,
        reference,
        fingerprint,
        valid);
  }
}
