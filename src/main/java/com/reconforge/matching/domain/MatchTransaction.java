package com.reconforge.matching.domain;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.UUID;

/** Minimal immutable transaction projection deliberately independent from persistence and jobs. */
public record MatchTransaction(
    UUID id,
    String externalTransactionId,
    LocalDate transactionDate,
    BigDecimal amount,
    String currency,
    String normalizedReference,
    String duplicateFingerprint,
    boolean valid) {}
