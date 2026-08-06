package com.reconforge.matching.domain;

import java.math.BigDecimal;
import java.util.UUID;

public record MatchingDecision(
    MatchingResultStatus status,
    UUID internalTransactionId,
    UUID externalTransactionId,
    BigDecimal confidence,
    MatchingExplanation explanation) {}
