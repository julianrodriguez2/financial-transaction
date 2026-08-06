package com.reconforge.matching.application;

import com.reconforge.matching.domain.MatchTransaction;
import com.reconforge.matching.domain.MatchingRuleConfig;
import java.util.List;

/** Query boundary for Phase 6 orchestration; candidate ranking remains in the pure engine. */
public interface MatchingCandidateRepository {

  List<MatchTransaction> findExternalCandidates(MatchTransaction internal, MatchingRuleConfig rule);
}
