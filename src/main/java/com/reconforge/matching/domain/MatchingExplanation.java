package com.reconforge.matching.domain;

import java.util.List;

public record MatchingExplanation(
    String precedence, List<ScoreComponent> components, String reason) {

  public MatchingExplanation {
    components = List.copyOf(components);
  }
}
