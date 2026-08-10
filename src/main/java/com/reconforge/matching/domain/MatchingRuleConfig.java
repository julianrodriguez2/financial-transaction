package com.reconforge.matching.domain;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.Objects;

/** Immutable configuration used by the pure matching engine and persisted rule snapshots. */
public record MatchingRuleConfig(
    int dateToleranceDays,
    BigDecimal amountTolerance,
    BigDecimal idWeight,
    BigDecimal referenceWeight,
    BigDecimal amountWeight,
    BigDecimal dateWeight,
    BigDecimal probableThreshold) {

  public MatchingRuleConfig {
    amountTolerance = normalizeMoney(amountTolerance, "amountTolerance");
    idWeight = normalizeScore(idWeight, "idWeight");
    referenceWeight = normalizeScore(referenceWeight, "referenceWeight");
    amountWeight = normalizeScore(amountWeight, "amountWeight");
    dateWeight = normalizeScore(dateWeight, "dateWeight");
    probableThreshold = normalizeScore(probableThreshold, "probableThreshold");
    if (dateToleranceDays < 0 || dateToleranceDays > 365) {
      throw new IllegalArgumentException("dateToleranceDays must be between 0 and 365.");
    }
    if (idWeight
            .add(referenceWeight)
            .add(amountWeight)
            .add(dateWeight)
            .compareTo(new BigDecimal("100.00"))
        != 0) {
      throw new IllegalArgumentException("Matching weights must add up to 100.");
    }
    if (probableThreshold.signum() <= 0) {
      throw new IllegalArgumentException("probableThreshold must be greater than zero.");
    }
  }

  private static BigDecimal normalizeMoney(BigDecimal value, String name) {
    Objects.requireNonNull(value, name + " is required.");
    try {
      BigDecimal normalized = value.setScale(4, RoundingMode.UNNECESSARY);
      if (normalized.signum() < 0) {
        throw new IllegalArgumentException(name + " cannot be negative.");
      }
      return normalized;
    } catch (ArithmeticException exception) {
      throw new IllegalArgumentException(name + " cannot have more than four decimal places.");
    }
  }

  private static BigDecimal normalizeScore(BigDecimal value, String name) {
    Objects.requireNonNull(value, name + " is required.");
    try {
      BigDecimal normalized = value.setScale(2, RoundingMode.UNNECESSARY);
      if (normalized.signum() < 0 || normalized.compareTo(new BigDecimal("100.00")) > 0) {
        throw new IllegalArgumentException(name + " must be between 0 and 100.");
      }
      return normalized;
    } catch (ArithmeticException exception) {
      throw new IllegalArgumentException(name + " cannot have more than two decimal places.");
    }
  }
}
