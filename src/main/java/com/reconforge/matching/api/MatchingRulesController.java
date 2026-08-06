package com.reconforge.matching.api;

import com.reconforge.matching.application.MatchingRuleService;
import com.reconforge.matching.domain.MatchingRule;
import com.reconforge.matching.domain.MatchingRuleConfig;
import com.reconforge.security.CurrentUserProvider;
import jakarta.validation.Valid;
import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import java.math.BigDecimal;
import java.time.Instant;
import java.util.List;
import java.util.UUID;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/matching-rules")
public class MatchingRulesController {

  private final MatchingRuleService matchingRuleService;
  private final CurrentUserProvider currentUserProvider;

  public MatchingRulesController(
      MatchingRuleService matchingRuleService, CurrentUserProvider currentUserProvider) {
    this.matchingRuleService = matchingRuleService;
    this.currentUserProvider = currentUserProvider;
  }

  @GetMapping
  public List<MatchingRuleResponse> findActive() {
    return matchingRuleService.findActive().stream().map(MatchingRuleResponse::from).toList();
  }

  @PostMapping
  @ResponseStatus(HttpStatus.CREATED)
  public MatchingRuleResponse create(@Valid @RequestBody MatchingRuleRequest request) {
    return MatchingRuleResponse.from(
        matchingRuleService.create(
            request.name(), request.toConfig(), currentUserProvider.requireCurrentUser()));
  }

  @PatchMapping("/{ruleId}")
  public MatchingRuleResponse revise(
      @PathVariable UUID ruleId, @Valid @RequestBody MatchingRuleRequest request) {
    return MatchingRuleResponse.from(
        matchingRuleService.revise(
            ruleId, request.name(), request.toConfig(), currentUserProvider.requireCurrentUser()));
  }

  public record MatchingRuleRequest(
      @NotBlank String name,
      @Min(0) @Max(365) int dateToleranceDays,
      @NotNull @DecimalMin("0.0000") BigDecimal amountTolerance,
      @NotNull @DecimalMin("0.00") BigDecimal idWeight,
      @NotNull @DecimalMin("0.00") BigDecimal referenceWeight,
      @NotNull @DecimalMin("0.00") BigDecimal amountWeight,
      @NotNull @DecimalMin("0.00") BigDecimal dateWeight,
      @NotNull @DecimalMin(value = "0.01") BigDecimal probableThreshold) {

    MatchingRuleConfig toConfig() {
      return new MatchingRuleConfig(
          dateToleranceDays,
          amountTolerance,
          idWeight,
          referenceWeight,
          amountWeight,
          dateWeight,
          probableThreshold);
    }
  }

  public record MatchingRuleResponse(
      UUID id,
      UUID matchingRuleSnapshotId,
      UUID ruleKey,
      String name,
      int ruleVersion,
      boolean enabled,
      MatchingRuleConfig configuration,
      Instant createdAt) {

    static MatchingRuleResponse from(MatchingRuleService.RuleVersion version) {
      MatchingRule rule = version.rule();
      return new MatchingRuleResponse(
          rule.getId(),
          version.snapshot().getId(),
          rule.getRuleKey(),
          rule.getName(),
          rule.getRuleVersion(),
          rule.isEnabled(),
          rule.config(),
          rule.getCreatedAt());
    }

    static MatchingRuleResponse from(MatchingRule rule) {
      return new MatchingRuleResponse(
          rule.getId(),
          null,
          rule.getRuleKey(),
          rule.getName(),
          rule.getRuleVersion(),
          rule.isEnabled(),
          rule.config(),
          rule.getCreatedAt());
    }
  }
}
