package com.reconforge.matching.application;

import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.reconforge.matching.domain.MatchingRuleConfig;
import java.math.BigDecimal;
import org.junit.jupiter.api.Test;

class MatchingRuleConfigTest {

  @Test
  void rejectsRoundingAndWeightConfigurationsThatCannotBeDeterministic() {
    assertThatThrownBy(
            () ->
                new MatchingRuleConfig(
                    1,
                    new BigDecimal("0.00001"),
                    new BigDecimal("40.00"),
                    new BigDecimal("30.00"),
                    new BigDecimal("20.00"),
                    new BigDecimal("10.00"),
                    new BigDecimal("75.00")))
        .isInstanceOf(IllegalArgumentException.class);
    assertThatThrownBy(
            () ->
                new MatchingRuleConfig(
                    1,
                    new BigDecimal("0.0100"),
                    new BigDecimal("40.00"),
                    new BigDecimal("30.00"),
                    new BigDecimal("20.00"),
                    new BigDecimal("20.00"),
                    new BigDecimal("75.00")))
        .isInstanceOf(IllegalArgumentException.class)
        .hasMessage("Matching weights must add up to 100.");
  }
}
