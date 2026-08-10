package com.reconforge.matching.application;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.reconforge.audit.application.AuditService;
import com.reconforge.audit.domain.AuditEventType;
import com.reconforge.matching.domain.MatchingRule;
import com.reconforge.matching.domain.MatchingRuleConfig;
import com.reconforge.matching.domain.MatchingRuleSnapshot;
import com.reconforge.matching.infrastructure.MatchingRuleRepository;
import com.reconforge.matching.infrastructure.MatchingRuleSnapshotRepository;
import com.reconforge.security.CurrentUser;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class MatchingRuleService {

  private final MatchingRuleRepository matchingRuleRepository;
  private final MatchingRuleSnapshotRepository snapshotRepository;
  private final ObjectMapper objectMapper;
  private final AuditService auditService;

  public MatchingRuleService(
      MatchingRuleRepository matchingRuleRepository,
      MatchingRuleSnapshotRepository snapshotRepository,
      ObjectMapper objectMapper,
      AuditService auditService) {
    this.matchingRuleRepository = matchingRuleRepository;
    this.snapshotRepository = snapshotRepository;
    this.objectMapper = objectMapper;
    this.auditService = auditService;
  }

  @PreAuthorize("hasRole('ADMIN')")
  @Transactional(readOnly = true)
  public List<MatchingRule> findActive() {
    return matchingRuleRepository.findAllByEnabledTrueOrderByNameAsc();
  }

  @PreAuthorize("hasRole('ADMIN')")
  @Transactional
  public RuleVersion create(String name, MatchingRuleConfig config, CurrentUser currentUser) {
    MatchingRule rule =
        matchingRuleRepository.save(new MatchingRule(UUID.randomUUID(), name.trim(), 1, config));
    MatchingRuleSnapshot snapshot =
        snapshotRepository.save(new MatchingRuleSnapshot(rule, objectMapper.valueToTree(config)));
    auditService.record(
        AuditEventType.MATCHING_RULE_CREATED,
        currentUser.id(),
        "MATCHING_RULE",
        rule.getId(),
        Map.of("ruleKey", rule.getRuleKey(), "ruleVersion", rule.getRuleVersion()));
    return new RuleVersion(rule, snapshot);
  }

  @PreAuthorize("hasRole('ADMIN')")
  @Transactional
  public RuleVersion revise(
      UUID id, String name, MatchingRuleConfig config, CurrentUser currentUser) {
    MatchingRule current =
        matchingRuleRepository
            .findByIdForUpdate(id)
            .orElseThrow(() -> new MatchingRuleNotFoundException(id));
    if (!current.isEnabled()) {
      throw new MatchingRuleStateException("Only the active rule version can be revised.");
    }
    current.supersede();
    matchingRuleRepository.saveAndFlush(current);
    MatchingRule revised =
        matchingRuleRepository.save(
            new MatchingRule(
                current.getRuleKey(), name.trim(), current.getRuleVersion() + 1, config));
    MatchingRuleSnapshot snapshot =
        snapshotRepository.save(
            new MatchingRuleSnapshot(revised, objectMapper.valueToTree(config)));
    auditService.record(
        AuditEventType.MATCHING_RULE_REVISED,
        currentUser.id(),
        "MATCHING_RULE",
        revised.getId(),
        Map.of("ruleKey", revised.getRuleKey(), "ruleVersion", revised.getRuleVersion()));
    return new RuleVersion(revised, snapshot);
  }

  public record RuleVersion(MatchingRule rule, MatchingRuleSnapshot snapshot) {}
}
