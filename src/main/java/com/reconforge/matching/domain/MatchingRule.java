package com.reconforge.matching.domain;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import jakarta.persistence.Version;
import java.math.BigDecimal;
import java.time.Instant;
import java.util.UUID;

@Entity
@Table(name = "matching_rules")
public class MatchingRule {

  @Id
  @GeneratedValue(strategy = GenerationType.UUID)
  private UUID id;

  @Column(name = "rule_key", nullable = false, updatable = false)
  private UUID ruleKey;

  @Column(nullable = false, length = 100)
  private String name;

  @Column(name = "rule_version", nullable = false, updatable = false)
  private int ruleVersion;

  @Column(nullable = false)
  private boolean enabled;

  @Column(name = "date_tolerance_days", nullable = false)
  private int dateToleranceDays;

  @Column(name = "amount_tolerance", nullable = false, precision = 19, scale = 4)
  private BigDecimal amountTolerance;

  @Column(name = "id_weight", nullable = false, precision = 5, scale = 2)
  private BigDecimal idWeight;

  @Column(name = "reference_weight", nullable = false, precision = 5, scale = 2)
  private BigDecimal referenceWeight;

  @Column(name = "amount_weight", nullable = false, precision = 5, scale = 2)
  private BigDecimal amountWeight;

  @Column(name = "date_weight", nullable = false, precision = 5, scale = 2)
  private BigDecimal dateWeight;

  @Column(name = "probable_threshold", nullable = false, precision = 5, scale = 2)
  private BigDecimal probableThreshold;

  @Version private long version;

  @Column(name = "created_at", nullable = false, updatable = false)
  private Instant createdAt;

  @Column(name = "updated_at", nullable = false)
  private Instant updatedAt;

  protected MatchingRule() {}

  public MatchingRule(UUID ruleKey, String name, int ruleVersion, MatchingRuleConfig config) {
    this.ruleKey = ruleKey;
    this.name = name;
    this.ruleVersion = ruleVersion;
    this.enabled = true;
    this.dateToleranceDays = config.dateToleranceDays();
    this.amountTolerance = config.amountTolerance();
    this.idWeight = config.idWeight();
    this.referenceWeight = config.referenceWeight();
    this.amountWeight = config.amountWeight();
    this.dateWeight = config.dateWeight();
    this.probableThreshold = config.probableThreshold();
    this.createdAt = Instant.now();
    this.updatedAt = createdAt;
  }

  public UUID getId() {
    return id;
  }

  public UUID getRuleKey() {
    return ruleKey;
  }

  public String getName() {
    return name;
  }

  public int getRuleVersion() {
    return ruleVersion;
  }

  public boolean isEnabled() {
    return enabled;
  }

  public long getVersion() {
    return version;
  }

  public Instant getCreatedAt() {
    return createdAt;
  }

  public Instant getUpdatedAt() {
    return updatedAt;
  }

  public MatchingRuleConfig config() {
    return new MatchingRuleConfig(
        dateToleranceDays,
        amountTolerance,
        idWeight,
        referenceWeight,
        amountWeight,
        dateWeight,
        probableThreshold);
  }

  public void supersede() {
    enabled = false;
    updatedAt = Instant.now();
  }
}
