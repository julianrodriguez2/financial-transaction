package com.reconforge.importing.application;

import com.reconforge.audit.application.AuditService;
import com.reconforge.audit.domain.AuditEventType;
import com.reconforge.importing.domain.ColumnMapping;
import com.reconforge.importing.domain.ImportBatch;
import com.reconforge.importing.domain.ImportedFile;
import com.reconforge.importing.domain.SourceType;
import com.reconforge.importing.infrastructure.ColumnMappingRepository;
import com.reconforge.importing.infrastructure.ImportedFileRepository;
import com.reconforge.security.CurrentUser;
import com.reconforge.storage.FileSizeLimitExceededException;
import com.reconforge.storage.FileStorage;
import com.reconforge.storage.StagedFile;
import com.reconforge.storage.StorageException;
import java.io.IOException;
import java.util.Map;
import java.util.UUID;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.stereotype.Service;
import org.springframework.web.multipart.MultipartFile;

@Service
public class ImportRegistrationService {

  private final ColumnMappingRepository columnMappingRepository;
  private final ImportedFileRepository importedFileRepository;
  private final ImportRegistrationPersistence persistence;
  private final FilenamePolicy filenamePolicy;
  private final CsvPreflightValidator csvPreflightValidator;
  private final UploadRateLimiter uploadRateLimiter;
  private final ImportUploadProperties properties;
  private final FileStorage fileStorage;
  private final AuditService auditService;

  public ImportRegistrationService(
      ColumnMappingRepository columnMappingRepository,
      ImportedFileRepository importedFileRepository,
      ImportRegistrationPersistence persistence,
      FilenamePolicy filenamePolicy,
      CsvPreflightValidator csvPreflightValidator,
      UploadRateLimiter uploadRateLimiter,
      ImportUploadProperties properties,
      FileStorage fileStorage,
      AuditService auditService) {
    this.columnMappingRepository = columnMappingRepository;
    this.importedFileRepository = importedFileRepository;
    this.persistence = persistence;
    this.filenamePolicy = filenamePolicy;
    this.csvPreflightValidator = csvPreflightValidator;
    this.uploadRateLimiter = uploadRateLimiter;
    this.properties = properties;
    this.fileStorage = fileStorage;
    this.auditService = auditService;
  }

  @PreAuthorize("hasAnyRole('ADMIN', 'ANALYST')")
  public RegisteredImport register(
      MultipartFile upload,
      SourceType sourceType,
      String mappingName,
      CurrentUser currentUser,
      String rateLimitKey) {
    StagedFile stagedFile = null;
    try {
      uploadRateLimiter.check(rateLimitKey);
      validateUploadMetadata(upload);
      ColumnMapping mapping = findMapping(mappingName, sourceType);
      String extension = filenamePolicy.validate(upload.getOriginalFilename());
      stagedFile = fileStorage.stage(upload.getInputStream(), properties.maximumBytes().toBytes());
      CsvPreflightValidator.PreflightResult preflight =
          csvPreflightValidator.validate(stagedFile.temporaryPath(), mapping);

      ImportedFile existing =
          importedFileRepository
              .findBySourceTypeAndChecksum(sourceType, stagedFile.checksum())
              .orElse(null);
      if (existing != null) {
        throw duplicate(existing);
      }

      String storageKey = fileStorage.generateStorageKey(extension);
      ImportRegistrationPersistence.RegisteredImport registered;
      try {
        registered =
            persistence.persist(
                currentUser.id(),
                sourceType,
                mapping,
                storageKey,
                upload.getOriginalFilename(),
                stagedFile.checksum(),
                stagedFile.byteSize(),
                preflight.rowCount(),
                preflight.charset());
      } catch (DataIntegrityViolationException exception) {
        ImportedFile duplicate =
            importedFileRepository
                .findBySourceTypeAndChecksum(sourceType, stagedFile.checksum())
                .orElseThrow(() -> exception);
        throw duplicate(duplicate);
      }

      try {
        fileStorage.commit(stagedFile, storageKey);
      } catch (IOException | StorageException exception) {
        removeIncompleteRegistration(registered.batch().getId(), storageKey);
        throw new UploadRejectedException(
            "STORAGE_FAILURE", "The upload could not be staged safely.");
      }

      auditService.record(
          AuditEventType.IMPORT_UPLOAD_SUCCEEDED,
          currentUser.id(),
          "IMPORT_BATCH",
          registered.batch().getId(),
          Map.of(
              "sourceType", sourceType.name(),
              "mappingVersion", mapping.getMappingVersion(),
              "checksum", stagedFile.checksum(),
              "rowCount", preflight.rowCount()));
      return new RegisteredImport(registered.batch(), registered.file(), mapping);
    } catch (DuplicateUploadException exception) {
      auditService.record(
          AuditEventType.IMPORT_UPLOAD_DUPLICATE,
          currentUser.id(),
          "IMPORT_BATCH",
          exception.getExistingImportId(),
          Map.of("sourceType", sourceType.name(), "checksum", exception.getChecksum()));
      throw exception;
    } catch (UploadRateLimitExceededException exception) {
      auditRejected(currentUser, "RATE_LIMITED");
      throw exception;
    } catch (FileSizeLimitExceededException exception) {
      auditRejected(currentUser, "UPLOAD_TOO_LARGE");
      throw new UploadTooLargeException();
    } catch (UploadRejectedException exception) {
      auditRejected(currentUser, exception.getCode());
      throw exception;
    } catch (IOException | StorageException exception) {
      auditRejected(currentUser, "STORAGE_FAILURE");
      throw new UploadRejectedException(
          "STORAGE_FAILURE", "The upload could not be staged safely.");
    } finally {
      if (stagedFile != null) {
        fileStorage.discard(stagedFile);
      }
    }
  }

  private void validateUploadMetadata(MultipartFile upload) {
    if (upload == null || upload.isEmpty()) {
      throw new UploadRejectedException("EMPTY_FILE", "A non-empty CSV file is required.");
    }
    if (upload.getSize() > properties.maximumBytes().toBytes()) {
      throw new UploadTooLargeException();
    }
    String contentType = upload.getContentType();
    if (contentType != null
        && !contentType.equalsIgnoreCase("text/csv")
        && !contentType.equalsIgnoreCase("application/csv")
        && !contentType.equalsIgnoreCase("application/vnd.ms-excel")) {
      throw new UploadRejectedException(
          "UNSUPPORTED_CONTENT_TYPE", "The upload must identify as CSV content.");
    }
  }

  private ColumnMapping findMapping(String mappingName, SourceType sourceType) {
    if (mappingName == null || mappingName.isBlank()) {
      throw new UploadRejectedException("MISSING_MAPPING", "A column mapping name is required.");
    }
    return columnMappingRepository
        .findFirstByNameAndSourceTypeAndEnabledTrueOrderByMappingVersionDesc(
            mappingName, sourceType)
        .orElseThrow(
            () ->
                new UploadRejectedException(
                    "INVALID_MAPPING",
                    "The selected column mapping is unavailable for this source type."));
  }

  private DuplicateUploadException duplicate(ImportedFile importedFile) {
    return new DuplicateUploadException(
        importedFile.getImportBatchId(), importedFile.getSourceType(), importedFile.getChecksum());
  }

  private void auditRejected(CurrentUser currentUser, String reasonCode) {
    auditService.record(
        AuditEventType.IMPORT_UPLOAD_REJECTED,
        currentUser.id(),
        "IMPORT_UPLOAD",
        null,
        Map.of("reasonCode", reasonCode));
  }

  private void removeIncompleteRegistration(UUID importBatchId, String storageKey) {
    try {
      fileStorage.delete(storageKey);
    } catch (StorageException ignored) {
      // The persistence record remains the source of truth for a failed commit; cleanup is best
      // effort.
    }
    persistence.remove(importBatchId);
  }

  public record RegisteredImport(ImportBatch batch, ImportedFile file, ColumnMapping mapping) {}
}
