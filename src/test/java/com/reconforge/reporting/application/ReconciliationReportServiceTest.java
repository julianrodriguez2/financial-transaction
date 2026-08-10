package com.reconforge.reporting.application;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import com.reconforge.audit.application.AuditService;
import com.reconforge.matching.domain.MatchingResultStatus;
import com.reconforge.reconciliation.domain.ReconciliationResult;
import com.reconforge.reconciliation.domain.Resolution;
import com.reconforge.reconciliation.domain.ResolutionStatus;
import com.reconforge.reconciliation.infrastructure.ReconciliationJobRepository;
import com.reconforge.reconciliation.infrastructure.ReconciliationResultRepository;
import com.reconforge.reconciliation.infrastructure.ResolutionRepository;
import com.reconforge.transaction.infrastructure.TransactionRepository;
import java.math.BigDecimal;
import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.Test;

class ReconciliationReportServiceTest {

  @Test
  void calculatesCurrentClassificationTotalsDifferenceAndMatchPercentage() {
    ResolutionRepository resolutions = mock(ResolutionRepository.class);
    ReconciliationResult exact = result(MatchingResultStatus.MATCHED, "1.0000");
    ReconciliationResult probable = result(MatchingResultStatus.PROBABLE_MATCH, "2.0000");
    ReconciliationResult unmatched = result(MatchingResultStatus.UNMATCHED_INTERNAL, null);
    ReconciliationResult resolvedOriginal = result(MatchingResultStatus.DUPLICATE, "3.0000");
    Resolution resolved = mock(Resolution.class);
    UUID resolvedResultId = resolvedOriginal.getId();
    when(resolved.getReconciliationResultId()).thenReturn(resolvedResultId);
    when(resolved.getStatus()).thenReturn(ResolutionStatus.RESOLVED);
    when(resolutions.findAllByReconciliationResultIdIn(
            org.mockito.ArgumentMatchers.anyCollection()))
        .thenReturn(List.of(resolved));

    ReconciliationReportService.ReconciliationSummary summary =
        service(resolutions).calculate(List.of(exact, probable, unmatched, resolvedOriginal));

    assertThat(summary.totalResults()).isEqualTo(4);
    assertThat(summary.matchedResults()).isEqualTo(1);
    assertThat(summary.probableMatchResults()).isEqualTo(1);
    assertThat(summary.unmatchedInternalResults()).isEqualTo(1);
    assertThat(summary.duplicateResults()).isZero();
    assertThat(summary.resolvedResults()).isEqualTo(1);
    assertThat(summary.totalMonetaryDifference()).isEqualByComparingTo("6.0000");
    assertThat(summary.matchPercentage()).isEqualByComparingTo("25.00");
  }

  private ReconciliationReportService service(ResolutionRepository resolutions) {
    return new ReconciliationReportService(
        mock(ReconciliationJobRepository.class),
        mock(ReconciliationResultRepository.class),
        resolutions,
        mock(TransactionRepository.class),
        new CsvReportWriter(),
        mock(AuditService.class));
  }

  private ReconciliationResult result(MatchingResultStatus status, String difference) {
    ReconciliationResult result = mock(ReconciliationResult.class);
    when(result.getId()).thenReturn(UUID.randomUUID());
    when(result.getStatus()).thenReturn(status);
    when(result.getAmountDifference())
        .thenReturn(difference == null ? null : new BigDecimal(difference));
    return result;
  }
}
