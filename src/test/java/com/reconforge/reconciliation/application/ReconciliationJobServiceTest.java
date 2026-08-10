package com.reconforge.reconciliation.application;

import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import com.reconforge.importing.domain.ImportBatch;
import com.reconforge.importing.domain.ImportBatchStatus;
import com.reconforge.importing.domain.SourceType;
import com.reconforge.importing.infrastructure.ImportBatchRepository;
import com.reconforge.matching.infrastructure.MatchingRuleSnapshotRepository;
import com.reconforge.reconciliation.infrastructure.ReconciliationJobRepository;
import java.util.Optional;
import java.util.UUID;
import org.junit.jupiter.api.Test;

class ReconciliationJobServiceTest {
  @Test
  void rejectsImportsThatAreNotCompletedOrDoNotMatchExpectedSides() {
    ImportBatchRepository imports = mock(ImportBatchRepository.class);
    ImportBatch internal = mock(ImportBatch.class);
    when(internal.getSourceType()).thenReturn(SourceType.INTERNAL);
    when(internal.getStatus()).thenReturn(ImportBatchStatus.FAILED);
    UUID internalId = UUID.randomUUID();
    when(imports.findById(internalId)).thenReturn(Optional.of(internal));
    ReconciliationJobService service =
        new ReconciliationJobService(
            mock(ReconciliationJobRepository.class),
            imports,
            mock(MatchingRuleSnapshotRepository.class),
            mock(com.reconforge.batch.reconciliation.ReconciliationJobLifecycleService.class),
            mock(org.springframework.batch.core.launch.JobLauncher.class),
            mock(org.springframework.batch.core.Job.class),
            mock(com.reconforge.audit.application.AuditService.class));
    assertThatThrownBy(
            () ->
                service.createAndLaunch(
                    internalId, UUID.randomUUID(), UUID.randomUUID(), false, null))
        .isInstanceOf(ReconciliationStateException.class);
  }
}
