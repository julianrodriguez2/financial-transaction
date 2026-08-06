package com.reconforge.importing.domain;

import com.fasterxml.jackson.databind.JsonNode;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import jakarta.persistence.Version;
import java.time.Instant;
import java.util.List;
import java.util.UUID;
import org.hibernate.annotations.JdbcTypeCode;
import org.hibernate.type.SqlTypes;

@Entity
@Table(name = "column_mappings")
public class ColumnMapping {

  @Id private UUID id;

  @Column(nullable = false, length = 100)
  private String name;

  @Enumerated(EnumType.STRING)
  @Column(name = "source_type", nullable = false, length = 20)
  private SourceType sourceType;

  @Column(name = "mapping_version", nullable = false)
  private int mappingVersion;

  @JdbcTypeCode(SqlTypes.JSON)
  @Column(name = "required_headers", nullable = false, columnDefinition = "jsonb")
  private JsonNode requiredHeaders;

  @Column(nullable = false)
  private boolean enabled;

  @Version private long version;

  @Column(name = "created_at", nullable = false, updatable = false)
  private Instant createdAt;

  @Column(name = "updated_at", nullable = false)
  private Instant updatedAt;

  protected ColumnMapping() {}

  public ColumnMapping(
      UUID id,
      String name,
      SourceType sourceType,
      int mappingVersion,
      JsonNode requiredHeaders) {
    this.id = id;
    this.name = name;
    this.sourceType = sourceType;
    this.mappingVersion = mappingVersion;
    this.requiredHeaders = requiredHeaders;
    this.enabled = true;
    this.createdAt = Instant.now();
    this.updatedAt = createdAt;
  }

  public UUID getId() {
    return id;
  }

  public String getName() {
    return name;
  }

  public SourceType getSourceType() {
    return sourceType;
  }

  public int getMappingVersion() {
    return mappingVersion;
  }

  public boolean isEnabled() {
    return enabled;
  }

  public List<String> requiredHeaders() {
    return requiredHeaders == null
        ? List.of()
        : java.util.stream.StreamSupport.stream(requiredHeaders.spliterator(), false)
            .map(JsonNode::asText)
            .toList();
  }
}
