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
@Table(name = "import_batches")
public class ImportBatch {

  @Id
  @GeneratedValue(strategy = GenerationType.UUID)
  private UUID id;

  @Column(name = "owner_id", nullable = false, updatable = false)
  private UUID ownerId;

  @Enumerated(EnumType.STRING)
  @Column(name = "source_type", nullable = false, updatable = false, length = 20)
  private SourceType sourceType;

  @Column(name = "column_mapping_id", nullable = false, updatable = false)
  private UUID columnMappingId;

  @Column(name = "column_mapping_version", nullable = false, updatable = false)
  private int columnMappingVersion;

  @Enumerated(EnumType.STRING)
  @Column(nullable = false, length = 30)
  private ImportBatchStatus status;

  @Column(name = "total_records", nullable = false)
  private long totalRecords;

  @Column(name = "invalid_records", nullable = false)
  private long invalidRecords;

  @Column(name = "duplicate_records", nullable = false)
  private long duplicateRecords;

  @Version private long version;

  @Column(name = "created_at", nullable = false, updatable = false)
  private Instant createdAt;

  @Column(name = "updated_at", nullable = false)
  private Instant updatedAt;

  protected ImportBatch() {}

  public ImportBatch(UUID ownerId, SourceType sourceType, ColumnMapping columnMapping, long totalRecords) {
    this.ownerId = ownerId;
    this.sourceType = sourceType;
    this.columnMappingId = columnMapping.getId();
    this.columnMappingVersion = columnMapping.getMappingVersion();
    this.status = ImportBatchStatus.STAGED;
    this.totalRecords = totalRecords;
    this.createdAt = Instant.now();
    this.updatedAt = createdAt;
  }

  public UUID getId() {
    return id;
  }

  public UUID getOwnerId() {
    return ownerId;
  }

  public SourceType getSourceType() {
    return sourceType;
  }

  public UUID getColumnMappingId() {
    return columnMappingId;
  }

  public int getColumnMappingVersion() {
    return columnMappingVersion;
  }

  public ImportBatchStatus getStatus() {
    return status;
  }

  public long getTotalRecords() {
    return totalRecords;
  }

  public long getInvalidRecords() {
    return invalidRecords;
  }

  public long getDuplicateRecords() {
    return duplicateRecords;
  }

  public Instant getCreatedAt() {
    return createdAt;
  }

  public Instant getUpdatedAt() {
    return updatedAt;
  }
}
