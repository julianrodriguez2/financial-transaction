package com.reconforge.matching.application;

import java.util.UUID;

public class MatchingRuleNotFoundException extends RuntimeException {

  public MatchingRuleNotFoundException(UUID id) {
    super("Matching rule " + id + " does not exist.");
  }
}
