package com.reconforge.reconciliation.application;

import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.reconforge.audit.application.AuditService;
import com.reconforge.audit.domain.AuditEventType;
import com.reconforge.importing.domain.SourceType;
import com.reconforge.matching.domain.MatchingResultStatus;
import com.reconforge.reconciliation.domain.ReconciliationJob;
import com.reconforge.reconciliation.domain.ReconciliationResult;
import com.reconforge.reconciliation.domain.Resolution;
import com.reconforge.reconciliation.infrastructure.ReconciliationJobRepository;
import com.reconforge.reconciliation.infrastructure.ReconciliationResultRepository;
import com.reconforge.reconciliation.infrastructure.ResolutionHistoryRepository;
import com.reconforge.reconciliation.infrastructure.ResolutionRepository;
import com.reconforge.security.CurrentUser;
import com.reconforge.transaction.domain.Transaction;
import com.reconforge.transaction.domain.TransactionProcessingStatus;
import com.reconforge.transaction.infrastructure.TransactionRepository;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import org.junit.jupiter.api.Test;

class ResultReviewServiceTest {

  @Test
  void rejectsInvalidOriginalClassificationBeforeAnyManualLink() {
    UUID resultId = UUID.randomUUID();
    ReconciliationResult result = result(resultId, MatchingResultStatus.INVALID, UUID.randomUUID());
    ReconciliationResultRepository results = mock(ReconciliationResultRepository.class);
    when(results.findById(resultId)).thenReturn(Optional.of(result));

    assertThatThrownBy(
            () ->
                service(results)
                    .manualLink(
                        resultId,
                        UUID.randomUUID(),
                        UUID.randomUUID(),
                        "Attempt invalid link",
                        0,
                        actor()))
        .isInstanceOf(ResolutionStateException.class);
  }

  @Test
  void rejectsCrossCurrencyManualLink() {
    UUID resultId = UUID.randomUUID();
    UUID jobId = UUID.randomUUID();
    UUID internalId = UUID.randomUUID();
    UUID externalId = UUID.randomUUID();
    ReconciliationResultRepository results = mock(ReconciliationResultRepository.class);
    ReconciliationJobRepository jobs = mock(ReconciliationJobRepository.class);
    TransactionRepository transactions = mock(TransactionRepository.class);
    ReconciliationResult result = result(resultId, MatchingResultStatus.UNMATCHED_INTERNAL, jobId);
    when(results.findById(resultId)).thenReturn(Optional.of(result));
    ReconciliationJob job = job(UUID.randomUUID(), UUID.randomUUID(), jobId);
    when(jobs.findById(jobId)).thenReturn(Optional.of(job));
    Transaction internal = transaction(internalId, SourceType.INTERNAL, "USD");
    Transaction external = transaction(externalId, SourceType.EXTERNAL, "EUR");
    UUID expectedInternalBatchId = job.getInternalImportBatchId();
    UUID expectedExternalBatchId = job.getExternalImportBatchId();
    when(internal.getImportBatchId()).thenReturn(expectedInternalBatchId);
    when(external.getImportBatchId()).thenReturn(expectedExternalBatchId);
    when(transactions.findById(internalId)).thenReturn(Optional.of(internal));
    when(transactions.findById(externalId)).thenReturn(Optional.of(external));

    assertThatThrownBy(
            () ->
                service(results, jobs, transactions)
                    .manualLink(resultId, internalId, externalId, "Link", 0, actor()))
        .isInstanceOf(ResolutionStateException.class)
        .hasMessageContaining("same currency");
  }

  @Test
  void rejectsStaleExpectedVersionInsteadOfOverwritingResolution() {
    UUID resultId = UUID.randomUUID();
    ReconciliationResultRepository results = mock(ReconciliationResultRepository.class);
    ResolutionRepository resolutions = mock(ResolutionRepository.class);
    Resolution current = mock(Resolution.class);
    ReconciliationResult result =
        result(resultId, MatchingResultStatus.PROBABLE_MATCH, UUID.randomUUID());
    when(results.findById(resultId)).thenReturn(Optional.of(result));
    when(current.getVersion()).thenReturn(2L);
    when(resolutions.findByReconciliationResultIdForUpdate(resultId))
        .thenReturn(Optional.of(current));

    assertThatThrownBy(
            () ->
                service(
                        results,
                        mock(ReconciliationJobRepository.class),
                        mock(TransactionRepository.class),
                        resolutions)
                    .resolve(resultId, "Resolve", 1, actor()))
        .isInstanceOf(ResolutionStateException.class)
        .hasMessageContaining("refresh");
  }

  @Test
  void recordsManualLinkHistoryAndSafeAuditEvent() {
    UUID resultId = UUID.randomUUID();
    UUID jobId = UUID.randomUUID();
    UUID internalBatchId = UUID.randomUUID();
    UUID externalBatchId = UUID.randomUUID();
    UUID internalId = UUID.randomUUID();
    UUID externalId = UUID.randomUUID();
    ReconciliationResultRepository results = mock(ReconciliationResultRepository.class);
    ReconciliationJobRepository jobs = mock(ReconciliationJobRepository.class);
    TransactionRepository transactions = mock(TransactionRepository.class);
    ResolutionRepository resolutions = mock(ResolutionRepository.class);
    ResolutionHistoryRepository histories = mock(ResolutionHistoryRepository.class);
    AuditService audit = mock(AuditService.class);
    ReconciliationResult result = result(resultId, MatchingResultStatus.UNMATCHED_INTERNAL, jobId);
    when(results.findById(resultId)).thenReturn(Optional.of(result));
    ReconciliationJob job = job(internalBatchId, externalBatchId, jobId);
    when(jobs.findById(jobId)).thenReturn(Optional.of(job));
    Transaction internal = transaction(internalId, SourceType.INTERNAL, "USD");
    Transaction external = transaction(externalId, SourceType.EXTERNAL, "USD");
    when(internal.getImportBatchId()).thenReturn(internalBatchId);
    when(external.getImportBatchId()).thenReturn(externalBatchId);
    when(transactions.findById(internalId)).thenReturn(Optional.of(internal));
    when(transactions.findById(externalId)).thenReturn(Optional.of(external));
    when(resolutions.findByReconciliationResultIdForUpdate(resultId)).thenReturn(Optional.empty());
    when(resolutions.saveAndFlush(any(Resolution.class)))
        .thenAnswer(invocation -> invocation.getArgument(0));
    ResultReviewService service =
        new ResultReviewService(results, jobs, resolutions, histories, transactions, audit);

    service.manualLink(resultId, internalId, externalId, "Linked by review", 0, actor());

    verify(histories).save(any());
    verify(audit).record(any(AuditEventType.class), any(), any(), any(), any());
  }

  private ResultReviewService service(ReconciliationResultRepository results) {
    return service(
        results, mock(ReconciliationJobRepository.class), mock(TransactionRepository.class));
  }

  private ResultReviewService service(
      ReconciliationResultRepository results,
      ReconciliationJobRepository jobs,
      TransactionRepository transactions) {
    return service(results, jobs, transactions, mock(ResolutionRepository.class));
  }

  private ResultReviewService service(
      ReconciliationResultRepository results,
      ReconciliationJobRepository jobs,
      TransactionRepository transactions,
      ResolutionRepository resolutions) {
    return new ResultReviewService(
        results,
        jobs,
        resolutions,
        mock(ResolutionHistoryRepository.class),
        transactions,
        mock(AuditService.class));
  }

  private ReconciliationResult result(UUID id, MatchingResultStatus status, UUID jobId) {
    ReconciliationResult result = mock(ReconciliationResult.class);
    when(result.getId()).thenReturn(id);
    when(result.getStatus()).thenReturn(status);
    when(result.getReconciliationJobId()).thenReturn(jobId);
    return result;
  }

  private ReconciliationJob job(UUID internalBatchId, UUID externalBatchId, UUID jobId) {
    ReconciliationJob job = mock(ReconciliationJob.class);
    when(job.getId()).thenReturn(jobId);
    when(job.getInternalImportBatchId()).thenReturn(internalBatchId);
    when(job.getExternalImportBatchId()).thenReturn(externalBatchId);
    return job;
  }

  private Transaction transaction(UUID id, SourceType sourceType, String currency) {
    Transaction transaction = mock(Transaction.class);
    when(transaction.getId()).thenReturn(id);
    when(transaction.getSourceType()).thenReturn(sourceType);
    when(transaction.getCurrency()).thenReturn(currency);
    when(transaction.getProcessingStatus()).thenReturn(TransactionProcessingStatus.IMPORTED);
    return transaction;
  }

  private CurrentUser actor() {
    return new CurrentUser(
        UUID.randomUUID(), "analyst@example.test", Set.of(com.reconforge.user.domain.Role.ANALYST));
  }
}
