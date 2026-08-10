package com.reconforge.matching.domain;

import com.fasterxml.jackson.databind.JsonNode;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import java.time.Instant;
import java.util.UUID;
import org.hibernate.annotations.Immutable;
import org.hibernate.annotations.JdbcTypeCode;
import org.hibernate.type.SqlTypes;

@Entity
@Immutable
@Table(name = "matching_rule_snapshots")
public class MatchingRuleSnapshot {

  @Id
  @GeneratedValue(strategy = GenerationType.UUID)
  private UUID id;

  @Column(name = "matching_rule_id", nullable = false, updatable = false)
  private UUID matchingRuleId;

  @Column(name = "rule_key", nullable = false, updatable = false)
  private UUID ruleKey;

  @Column(name = "rule_version", nullable = false, updatable = false)
  private int ruleVersion;

  @JdbcTypeCode(SqlTypes.JSON)
  @Column(nullable = false, updatable = false, columnDefinition = "jsonb")
  private JsonNode configuration;

  @Column(name = "created_at", nullable = false, updatable = false)
  private Instant createdAt;

  protected MatchingRuleSnapshot() {}

  public MatchingRuleSnapshot(MatchingRule rule, JsonNode configuration) {
    this.matchingRuleId = rule.getId();
    this.ruleKey = rule.getRuleKey();
    this.ruleVersion = rule.getRuleVersion();
    this.configuration = configuration;
    this.createdAt = Instant.now();
  }

  public UUID getId() {
    return id;
  }

  public UUID getMatchingRuleId() {
    return matchingRuleId;
  }

  public UUID getRuleKey() {
    return ruleKey;
  }

  public int getRuleVersion() {
    return ruleVersion;
  }

  public JsonNode getConfiguration() {
    return configuration;
  }

  public Instant getCreatedAt() {
    return createdAt;
  }
}
