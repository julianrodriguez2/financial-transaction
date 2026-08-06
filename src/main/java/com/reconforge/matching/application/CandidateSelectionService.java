package com.reconforge.matching.application;

import com.reconforge.matching.domain.MatchTransaction;
import com.reconforge.matching.domain.MatchingRuleConfig;
import java.util.Comparator;
import java.util.List;

public class CandidateSelectionService {

  private final MatchingCandidateRepository matchingCandidateRepository;

  public CandidateSelectionService(MatchingCandidateRepository matchingCandidateRepository) {
    this.matchingCandidateRepository = matchingCandidateRepository;
  }

  public List<MatchTransaction> select(MatchTransaction internal, MatchingRuleConfig rule) {
    return matchingCandidateRepository.findExternalCandidates(internal, rule).stream()
        .filter(candidate -> candidate.valid() && candidate.currency().equals(internal.currency()))
        .sorted(Comparator.comparing(candidate -> candidate.id().toString()))
        .toList();
  }
}
