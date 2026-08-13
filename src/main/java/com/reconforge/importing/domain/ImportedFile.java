package com.reconforge.importing.domain;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import jakarta.persistence.Version;
import java.time.Instant;
import java.util.UUID;

@Entity
@Table(name = "imported_files")
public class ImportedFile {

  @Id
  @GeneratedValue(strategy = GenerationType.UUID)
  private UUID id;

  @Column(name = "import_batch_id", nullable = false, unique = true, updatable = false)
  private UUID importBatchId;

  @Enumerated(EnumType.STRING)
  @Column(name = "source_type", nullable = false, updatable = false, length = 20)
  private SourceType sourceType;

  @Column(name = "storage_key", nullable = false, unique = true, updatable = false, length = 255)
  private String storageKey;

  @Column(name = "display_name", nullable = false, updatable = false, length = 255)
  private String displayName;

  @Column(nullable = false, updatable = false, length = 64, columnDefinition = "char(64)")
  private String checksum;

  @Column(name = "byte_size", nullable = false, updatable = false)
  private long byteSize;

  @Column(name = "row_count", nullable = false, updatable = false)
  private long rowCount;

  @Column(nullable = false, updatable = false, length = 40)
  private String charset;

  @Enumerated(EnumType.STRING)
  @Column(nullable = false, length = 30)
  private ImportedFileStatus status;

  @Version private long version;

  @Column(name = "created_at", nullable = false, updatable = false)
  private Instant createdAt;

  protected ImportedFile() {}

  public ImportedFile(
      UUID importBatchId,
      SourceType sourceType,
      String storageKey,
      String displayName,
      String checksum,
      long byteSize,
      long rowCount,
      String charset) {
    this.importBatchId = importBatchId;
    this.sourceType = sourceType;
    this.storageKey = storageKey;
    this.displayName = displayName;
    this.checksum = checksum;
    this.byteSize = byteSize;
    this.rowCount = rowCount;
    this.charset = charset;
    this.status = ImportedFileStatus.STAGED;
    this.createdAt = Instant.now();
  }

  public UUID getId() {
    return id;
  }

  public UUID getImportBatchId() {
    return importBatchId;
  }

  public SourceType getSourceType() {
    return sourceType;
  }

  public String getStorageKey() {
    return storageKey;
  }

  public String getDisplayName() {
    return displayName;
  }

  public String getChecksum() {
    return checksum;
  }

  public long getByteSize() {
    return byteSize;
  }

  public long getRowCount() {
    return rowCount;
  }

  public String getCharset() {
    return charset;
  }

  public ImportedFileStatus getStatus() {
    return status;
  }

  public Instant getCreatedAt() {
    return createdAt;
  }
}
