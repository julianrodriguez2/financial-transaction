package com.reconforge.batch.reconciliation;

import com.reconforge.matching.domain.MatchingDecision;
import java.math.BigDecimal;

public record ReconciliationEnvelope(MatchingDecision decision, BigDecimal amountDifference) {}
