package com.reconforge.reconciliation.application;

import com.reconforge.audit.application.AuditService;
import com.reconforge.audit.domain.AuditEventType;
import com.reconforge.batch.reconciliation.ReconciliationJobLifecycleService;
import com.reconforge.importing.domain.ImportBatch;
import com.reconforge.importing.domain.ImportBatchStatus;
import com.reconforge.importing.domain.SourceType;
import com.reconforge.importing.infrastructure.ImportBatchRepository;
import com.reconforge.matching.infrastructure.MatchingRuleSnapshotRepository;
import com.reconforge.reconciliation.domain.ReconciliationJob;
import com.reconforge.reconciliation.domain.ReconciliationJobStatus;
import com.reconforge.reconciliation.infrastructure.ReconciliationJobRepository;
import com.reconforge.security.CurrentUser;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.springframework.batch.core.Job;
import org.springframework.batch.core.JobExecution;
import org.springframework.batch.core.JobParametersBuilder;
import org.springframework.batch.core.launch.JobLauncher;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.stereotype.Service;

@Service
public class ReconciliationJobService {

  private final ReconciliationJobRepository jobs;
  private final ImportBatchRepository imports;
  private final MatchingRuleSnapshotRepository snapshots;
  private final ReconciliationJobLifecycleService lifecycle;
  private final JobLauncher launcher;
  private final Job reconciliationJob;
  private final AuditService audit;

  public ReconciliationJobService(
      ReconciliationJobRepository jobs,
      ImportBatchRepository imports,
      MatchingRuleSnapshotRepository snapshots,
      ReconciliationJobLifecycleService lifecycle,
      JobLauncher launcher,
      @Qualifier("reconciliationJob") Job reconciliationJob,
      AuditService audit) {
    this.jobs = jobs;
    this.imports = imports;
    this.snapshots = snapshots;
    this.lifecycle = lifecycle;
    this.launcher = launcher;
    this.reconciliationJob = reconciliationJob;
    this.audit = audit;
  }

  @PreAuthorize("hasAnyRole('ADMIN', 'ANALYST')")
  public Launch createAndLaunch(
      UUID internalId, UUID externalId, UUID snapshotId, boolean allowRerun, CurrentUser actor) {
    requireImported(internalId, SourceType.INTERNAL);
    requireImported(externalId, SourceType.EXTERNAL);
    if (snapshots.findById(snapshotId).isEmpty()) {
      throw new ReconciliationStateException("Matching rule snapshot does not exist.");
    }
    if (jobs.existsByInternalImportBatchIdAndExternalImportBatchIdAndStatusIn(
        internalId,
        externalId,
        List.of(ReconciliationJobStatus.PENDING, ReconciliationJobStatus.RUNNING))) {
      throw new ReconciliationStateException(
          "An active reconciliation already exists for this import pair.");
    }
    List<ReconciliationJob> history =
        jobs.findByInternalImportBatchIdAndExternalImportBatchIdOrderByRerunNumberDesc(
            internalId, externalId);
    if (!history.isEmpty() && !allowRerun) {
      throw new ReconciliationStateException(
          "A historical run exists; set allowRerun to create a new numbered run.");
    }

    ReconciliationJob job;
    try {
      job =
          jobs.saveAndFlush(
              new ReconciliationJob(
                  internalId,
                  externalId,
                  snapshotId,
                  history.isEmpty() ? 1 : history.getFirst().getRerunNumber() + 1));
    } catch (DataIntegrityViolationException exception) {
      throw new ReconciliationStateException(
          "An active reconciliation already exists for this import pair.");
    }
    return launch(job, actor, false);
  }

  @PreAuthorize("hasAnyRole('ADMIN', 'ANALYST')")
  public Launch restart(UUID id, CurrentUser actor) {
    return launch(
        jobs.findById(id).orElseThrow(() -> new ReconciliationNotFoundException(id)), actor, true);
  }

  @PreAuthorize("hasAnyRole('ADMIN', 'ANALYST')")
  public Page<ReconciliationJob> findAll(Pageable pageable) {
    return jobs.findAllByOrderByCreatedAtDesc(pageable);
  }

  @PreAuthorize("hasAnyRole('ADMIN', 'ANALYST')")
  public ReconciliationJob findOne(UUID id) {
    return jobs.findById(id).orElseThrow(() -> new ReconciliationNotFoundException(id));
  }

  private Launch launch(ReconciliationJob job, CurrentUser actor, boolean restart) {
    if ((!restart && job.getStatus() != ReconciliationJobStatus.PENDING)
        || (restart && job.getStatus() != ReconciliationJobStatus.FAILED)) {
      throw new ReconciliationStateException(
          restart
              ? "Only failed reconciliation jobs can restart."
              : "Only pending reconciliation jobs can start.");
    }
    try {
      lifecycle.begin(job.getId(), restart);
    } catch (IllegalStateException exception) {
      throw new ReconciliationStateException("Reconciliation job state changed concurrently.");
    }
    try {
      audit.record(
          restart ? AuditEventType.RECONCILIATION_RESTARTED : AuditEventType.RECONCILIATION_STARTED,
          actor.id(),
          "RECONCILIATION_JOB",
          job.getId(),
          Map.of("rerunNumber", job.getRerunNumber()));
      JobExecution execution =
          launcher.run(
              reconciliationJob,
              new JobParametersBuilder()
                  .addString("reconciliationJobId", job.getId().toString())
                  .addString("actorId", actor.id().toString(), false)
                  .toJobParameters());
      return new Launch(job.getId(), execution.getId(), execution.getStatus().name());
    } catch (Exception exception) {
      lifecycle.failToLaunch(job.getId(), actor.id());
      throw new ReconciliationStateException("The reconciliation job could not be launched.");
    }
  }

  private ImportBatch requireImported(UUID id, SourceType type) {
    ImportBatch batch =
        imports
            .findById(id)
            .orElseThrow(
                () -> new ReconciliationStateException("Selected import batch does not exist."));
    if (batch.getSourceType() != type || batch.getStatus() != ImportBatchStatus.IMPORTED) {
      throw new ReconciliationStateException(
          "Both selected batches must be completed imports of the expected source type.");
    }
    return batch;
  }

  public record Launch(UUID reconciliationJobId, Long batchExecutionId, String batchStatus) {}
}
