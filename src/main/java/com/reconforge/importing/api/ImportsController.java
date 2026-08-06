package com.reconforge.importing.api;

import com.reconforge.importing.application.ImportQueryService;
import com.reconforge.importing.application.ImportRegistrationService;
import com.reconforge.importing.application.ImportJobService;
import com.reconforge.importing.domain.ImportBatch;
import com.reconforge.importing.domain.ImportBatchStatus;
import com.reconforge.importing.domain.ColumnMapping;
import com.reconforge.importing.domain.ImportedFile;
import com.reconforge.importing.domain.ImportedFileStatus;
import com.reconforge.importing.domain.SourceType;
import com.reconforge.security.CurrentUserProvider;
import jakarta.servlet.http.HttpServletRequest;
import java.net.URI;
import java.time.Instant;
import java.util.UUID;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.web.PageableDefault;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.multipart.MultipartFile;

@RestController
@RequestMapping("/api/imports")
public class ImportsController {

  private final ImportRegistrationService importRegistrationService;
  private final ImportQueryService importQueryService;
  private final ImportJobService importJobService;
  private final CurrentUserProvider currentUserProvider;

  public ImportsController(
      ImportRegistrationService importRegistrationService,
      ImportQueryService importQueryService,
      ImportJobService importJobService,
      CurrentUserProvider currentUserProvider) {
    this.importRegistrationService = importRegistrationService;
    this.importQueryService = importQueryService;
    this.importJobService = importJobService;
    this.currentUserProvider = currentUserProvider;
  }

  @PostMapping(consumes = "multipart/form-data")
  public ResponseEntity<ImportResponse> upload(
      @RequestParam("file") MultipartFile file,
      @RequestParam SourceType sourceType,
      @RequestParam String mapping,
      HttpServletRequest request) {
    var currentUser = currentUserProvider.requireCurrentUser();
    var registered =
        importRegistrationService.register(
            file,
            sourceType,
            mapping,
            currentUser,
            "user:" + currentUser.id() + ":ip:" + request.getRemoteAddr());
    ImportResponse response =
        ImportResponse.from(registered.batch(), registered.file(), registered.mapping());
    return ResponseEntity.created(URI.create("/api/imports/" + response.id())).body(response);
  }

  @GetMapping
  public Page<ImportResponse> findAll(@PageableDefault(size = 25) Pageable pageable) {
    return importQueryService
        .findAll(pageable)
        .map(view -> ImportResponse.from(view.batch(), view.file(), view.mapping()));
  }

  @GetMapping("/{importId}")
  public ImportResponse findById(@PathVariable UUID importId) {
    var view = importQueryService.findById(importId);
    return ImportResponse.from(view.batch(), view.file(), view.mapping());
  }

  @PostMapping("/{importId}/start")
  public ResponseEntity<ImportJobService.ImportLaunch> start(@PathVariable UUID importId) {
    return ResponseEntity.accepted()
        .body(importJobService.start(importId, currentUserProvider.requireCurrentUser()));
  }

  @GetMapping("/{importId}/progress")
  public ImportJobService.ImportProgress progress(@PathVariable UUID importId) {
    return importJobService.progress(importId);
  }

  @PostMapping("/{importId}/restart")
  public ResponseEntity<ImportJobService.ImportLaunch> restart(@PathVariable UUID importId) {
    return ResponseEntity.accepted()
        .body(importJobService.restart(importId, currentUserProvider.requireCurrentUser()));
  }

  public record ImportResponse(
      UUID id,
      UUID ownerId,
      SourceType sourceType,
      String mappingName,
      UUID mappingId,
      int mappingVersion,
      ImportBatchStatus status,
      long totalRecords,
      long processedRecords,
      long invalidRecords,
      long duplicateRecords,
      Instant createdAt,
      Instant updatedAt,
      ImportedFileResponse file) {

    static ImportResponse from(ImportBatch batch, ImportedFile file, ColumnMapping mapping) {
      return new ImportResponse(
          batch.getId(),
          batch.getOwnerId(),
          batch.getSourceType(),
          mapping == null ? null : mapping.getName(),
          batch.getColumnMappingId(),
          batch.getColumnMappingVersion(),
          batch.getStatus(),
          batch.getTotalRecords(),
          batch.getProcessedRecords(),
          batch.getInvalidRecords(),
          batch.getDuplicateRecords(),
          batch.getCreatedAt(),
          batch.getUpdatedAt(),
          ImportedFileResponse.from(file));
    }
  }

  public record ImportedFileResponse(
      UUID id,
      String displayName,
      String checksum,
      long byteSize,
      long rowCount,
      String charset,
      ImportedFileStatus status,
      Instant createdAt) {

    static ImportedFileResponse from(ImportedFile file) {
      return new ImportedFileResponse(
          file.getId(),
          file.getDisplayName(),
          file.getChecksum(),
          file.getByteSize(),
          file.getRowCount(),
          file.getCharset(),
          file.getStatus(),
          file.getCreatedAt());
    }
  }
}
