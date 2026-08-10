package com.reconforge.matching.application;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.reconforge.matching.domain.MatchTransaction;
import com.reconforge.matching.domain.MatchingRuleConfig;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.mockito.Mockito;

class CandidateSelectionServiceTest {

  @Test
  void delegatesToCandidateRepositoryThenFiltersCrossCurrencyAndOrdersById() {
    MatchingCandidateRepository repository = Mockito.mock(MatchingCandidateRepository.class);
    CandidateSelectionService service = new CandidateSelectionService(repository);
    MatchTransaction internal =
        transaction(UUID.fromString("00000000-0000-0000-0000-000000000002"), "USD", true);
    MatchTransaction eur =
        transaction(UUID.fromString("00000000-0000-0000-0000-000000000001"), "EUR", true);
    MatchTransaction usd =
        transaction(UUID.fromString("00000000-0000-0000-0000-000000000003"), "USD", true);
    MatchingRuleConfig rule = rule();
    when(repository.findExternalCandidates(internal, rule)).thenReturn(List.of(usd, eur));

    assertThat(service.select(internal, rule)).containsExactly(usd);
    verify(repository).findExternalCandidates(internal, rule);
  }

  private MatchingRuleConfig rule() {
    return new MatchingRuleConfig(
        1,
        new BigDecimal("0.0100"),
        new BigDecimal("25.00"),
        new BigDecimal("25.00"),
        new BigDecimal("25.00"),
        new BigDecimal("25.00"),
        new BigDecimal("75.00"));
  }

  private MatchTransaction transaction(UUID id, String currency, boolean valid) {
    return new MatchTransaction(
        id,
        "ID",
        LocalDate.of(2026, 8, 5),
        new BigDecimal("10.0000"),
        currency,
        "REF",
        "fingerprint-" + id,
        valid);
  }
}
