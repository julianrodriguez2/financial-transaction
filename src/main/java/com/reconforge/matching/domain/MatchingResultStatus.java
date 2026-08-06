package com.reconforge.matching.domain;

public enum MatchingResultStatus {
  MATCHED,
  PROBABLE_MATCH,
  UNMATCHED_INTERNAL,
  UNMATCHED_EXTERNAL,
  DUPLICATE,
  INVALID,
  RESOLVED
}
