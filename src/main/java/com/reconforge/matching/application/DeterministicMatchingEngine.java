package com.reconforge.matching.application;

import com.reconforge.matching.domain.MatchTransaction;
import com.reconforge.matching.domain.MatchingDecision;
import com.reconforge.matching.domain.MatchingExplanation;
import com.reconforge.matching.domain.MatchingResultStatus;
import com.reconforge.matching.domain.MatchingRuleConfig;
import com.reconforge.matching.domain.ScoreComponent;
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.temporal.ChronoUnit;
import java.util.ArrayList;
import java.util.Collection;
import java.util.Comparator;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import org.springframework.stereotype.Component;

@Component
public class DeterministicMatchingEngine {

  private static final BigDecimal ONE_HUNDRED = new BigDecimal("100.00");
  private static final Comparator<MatchTransaction> BY_ID =
      Comparator.comparing(value -> value.id().toString());

  public List<MatchingDecision> evaluate(
      Collection<MatchTransaction> internalTransactions,
      Collection<MatchTransaction> externalTransactions,
      MatchingRuleConfig rule) {
    List<MatchTransaction> internal = internalTransactions.stream().sorted(BY_ID).toList();
    List<MatchTransaction> external = externalTransactions.stream().sorted(BY_ID).toList();
    List<MatchingDecision> decisions = new ArrayList<>();
    Set<UUID> unavailable = new HashSet<>();

    excludeInvalid(internal, true, decisions, unavailable);
    excludeInvalid(external, false, decisions, unavailable);
    excludeDuplicates(internal, true, decisions, unavailable);
    excludeDuplicates(external, false, decisions, unavailable);

    List<Candidate> exactCandidates = exactCandidates(internal, external, unavailable);
    resolveOneToOne(
        exactCandidates,
        MatchingResultStatus.MATCHED,
        decisions,
        unavailable,
        rule,
        "EXACT_ONE_TO_ONE");
    excludeAmbiguous(exactCandidates, decisions, unavailable, "AMBIGUOUS_EXACT_CANDIDATES");

    List<Candidate> probableCandidates = probableCandidates(internal, external, unavailable, rule);
    List<Candidate> thresholdCandidates =
        probableCandidates.stream()
            .filter(candidate -> candidate.confidence().compareTo(rule.probableThreshold()) >= 0)
            .toList();
    resolveOneToOne(
        thresholdCandidates,
        MatchingResultStatus.PROBABLE_MATCH,
        decisions,
        unavailable,
        rule,
        "PROBABLE_UNAMBIGUOUS");
    excludeAmbiguous(thresholdCandidates, decisions, unavailable, "AMBIGUOUS_PROBABLE_CANDIDATES");

    internal.stream()
        .filter(transaction -> !unavailable.contains(transaction.id()))
        .forEach(
            transaction ->
                decisions.add(
                    decision(
                        MatchingResultStatus.UNMATCHED_INTERNAL,
                        transaction.id(),
                        null,
                        BigDecimal.ZERO,
                        "UNMATCHED",
                        List.of(),
                        "No eligible external candidate met the configured threshold.")));
    external.stream()
        .filter(transaction -> !unavailable.contains(transaction.id()))
        .forEach(
            transaction ->
                decisions.add(
                    decision(
                        MatchingResultStatus.UNMATCHED_EXTERNAL,
                        null,
                        transaction.id(),
                        BigDecimal.ZERO,
                        "UNMATCHED",
                        List.of(),
                        "No eligible internal candidate met the configured threshold.")));

    return decisions.stream()
        .sorted(
            Comparator.comparing(
                    (MatchingDecision decision) ->
                        decision.internalTransactionId() == null
                            ? "~"
                            : decision.internalTransactionId().toString())
                .thenComparing(
                    decision ->
                        decision.externalTransactionId() == null
                            ? "~"
                            : decision.externalTransactionId().toString())
                .thenComparing(decision -> decision.status().name()))
        .toList();
  }

  private void excludeInvalid(
      List<MatchTransaction> transactions,
      boolean internal,
      List<MatchingDecision> decisions,
      Set<UUID> unavailable) {
    transactions.stream()
        .filter(transaction -> !transaction.valid())
        .forEach(
            transaction -> {
              unavailable.add(transaction.id());
              decisions.add(
                  decision(
                      MatchingResultStatus.INVALID,
                      internal ? transaction.id() : null,
                      internal ? null : transaction.id(),
                      BigDecimal.ZERO,
                      "INVALID_EXCLUDED",
                      List.of(),
                      "Invalid transactions are excluded before candidate selection."));
            });
  }

  private void excludeDuplicates(
      List<MatchTransaction> transactions,
      boolean internal,
      List<MatchingDecision> decisions,
      Set<UUID> unavailable) {
    Map<String, List<MatchTransaction>> byFingerprint = new HashMap<>();
    transactions.stream()
        .filter(
            transaction ->
                !unavailable.contains(transaction.id())
                    && transaction.duplicateFingerprint() != null
                    && !transaction.duplicateFingerprint().isBlank())
        .forEach(
            transaction ->
                byFingerprint
                    .computeIfAbsent(
                        transaction.duplicateFingerprint(), ignored -> new ArrayList<>())
                    .add(transaction));
    byFingerprint.values().stream()
        .filter(group -> group.size() > 1)
        .flatMap(Collection::stream)
        .forEach(
            transaction -> {
              if (unavailable.add(transaction.id())) {
                decisions.add(
                    decision(
                        MatchingResultStatus.DUPLICATE,
                        internal ? transaction.id() : null,
                        internal ? null : transaction.id(),
                        BigDecimal.ZERO,
                        "DUPLICATE_PRECEDENCE",
                        List.of(),
                        "Transactions with a repeated duplicate fingerprint require review."));
              }
            });
  }

  private List<Candidate> exactCandidates(
      List<MatchTransaction> internal, List<MatchTransaction> external, Set<UUID> unavailable) {
    List<Candidate> candidates = new ArrayList<>();
    for (MatchTransaction left : internal) {
      for (MatchTransaction right : external) {
        if (!unavailable.contains(left.id())
            && !unavailable.contains(right.id())
            && sameCurrency(left, right)
            && left.externalTransactionId().equals(right.externalTransactionId())
            && left.amount().compareTo(right.amount()) == 0) {
          candidates.add(
              new Candidate(
                  left, right, ONE_HUNDRED, exactComponents(), "Exact ID and amount match."));
        }
      }
    }
    return candidates;
  }

  private List<Candidate> probableCandidates(
      List<MatchTransaction> internal,
      List<MatchTransaction> external,
      Set<UUID> unavailable,
      MatchingRuleConfig rule) {
    List<Candidate> candidates = new ArrayList<>();
    for (MatchTransaction left : internal) {
      for (MatchTransaction right : external) {
        if (unavailable.contains(left.id())
            || unavailable.contains(right.id())
            || !sameCurrency(left, right)) {
          continue;
        }
        if (!left.externalTransactionId().equals(right.externalTransactionId())
            && !left.normalizedReference().equals(right.normalizedReference())) {
          continue;
        }
        List<ScoreComponent> components = score(left, right, rule);
        BigDecimal confidence =
            components.stream()
                .map(ScoreComponent::awardedPoints)
                .reduce(BigDecimal.ZERO, BigDecimal::add);
        candidates.add(
            new Candidate(left, right, confidence, components, "Weighted candidate score."));
      }
    }
    return candidates;
  }

  private void resolveOneToOne(
      List<Candidate> candidates,
      MatchingResultStatus status,
      List<MatchingDecision> decisions,
      Set<UUID> unavailable,
      MatchingRuleConfig rule,
      String precedence) {
    Map<UUID, Long> internalDegree = degrees(candidates, true);
    Map<UUID, Long> externalDegree = degrees(candidates, false);
    candidates.stream()
        .filter(
            candidate ->
                internalDegree.get(candidate.internal().id()) == 1
                    && externalDegree.get(candidate.external().id()) == 1
                    && !unavailable.contains(candidate.internal().id())
                    && !unavailable.contains(candidate.external().id()))
        .forEach(
            candidate -> {
              unavailable.add(candidate.internal().id());
              unavailable.add(candidate.external().id());
              decisions.add(
                  decision(
                      status,
                      candidate.internal().id(),
                      candidate.external().id(),
                      candidate.confidence(),
                      precedence,
                      candidate.components(),
                      candidate.reason()));
            });
  }

  private void excludeAmbiguous(
      List<Candidate> candidates,
      List<MatchingDecision> decisions,
      Set<UUID> unavailable,
      String reason) {
    Map<UUID, Long> internalDegree = degrees(candidates, true);
    Map<UUID, Long> externalDegree = degrees(candidates, false);
    candidates.stream()
        .filter(
            candidate ->
                (internalDegree.get(candidate.internal().id()) > 1
                        || externalDegree.get(candidate.external().id()) > 1)
                    && !unavailable.contains(candidate.internal().id())
                    && !unavailable.contains(candidate.external().id()))
        .forEach(
            candidate -> {
              if (unavailable.add(candidate.internal().id())) {
                decisions.add(
                    decision(
                        MatchingResultStatus.DUPLICATE,
                        candidate.internal().id(),
                        null,
                        BigDecimal.ZERO,
                        reason,
                        List.of(),
                        "Multiple eligible candidates prevent an automatic match."));
              }
              if (unavailable.add(candidate.external().id())) {
                decisions.add(
                    decision(
                        MatchingResultStatus.DUPLICATE,
                        null,
                        candidate.external().id(),
                        BigDecimal.ZERO,
                        reason,
                        List.of(),
                        "Multiple eligible candidates prevent an automatic match."));
              }
            });
  }

  private Map<UUID, Long> degrees(List<Candidate> candidates, boolean internal) {
    Map<UUID, Long> degrees = new HashMap<>();
    candidates.forEach(
        candidate ->
            degrees.merge(
                internal ? candidate.internal().id() : candidate.external().id(), 1L, Long::sum));
    return degrees;
  }

  private List<ScoreComponent> score(
      MatchTransaction internal, MatchTransaction external, MatchingRuleConfig rule) {
    boolean sameId = internal.externalTransactionId().equals(external.externalTransactionId());
    boolean sameReference = internal.normalizedReference().equals(external.normalizedReference());
    BigDecimal amountDifference = internal.amount().subtract(external.amount()).abs();
    long dateDifference =
        Math.abs(ChronoUnit.DAYS.between(internal.transactionDate(), external.transactionDate()));
    return List.of(
        component(
            "EXTERNAL_ID", rule.idWeight(), sameId ? BigDecimal.ONE : BigDecimal.ZERO, sameId),
        component(
            "REFERENCE",
            rule.referenceWeight(),
            sameReference ? BigDecimal.ONE : BigDecimal.ZERO,
            sameReference),
        component(
            "AMOUNT",
            rule.amountWeight(),
            closeness(amountDifference, rule.amountTolerance()),
            amountDifference.compareTo(rule.amountTolerance()) <= 0),
        component(
            "DATE",
            rule.dateWeight(),
            closeness(dateDifference, rule.dateToleranceDays()),
            dateDifference <= rule.dateToleranceDays()));
  }

  private ScoreComponent component(
      String criterion, BigDecimal weight, BigDecimal factor, boolean matched) {
    return new ScoreComponent(
        criterion, weight.multiply(factor).setScale(2, RoundingMode.HALF_UP), matched);
  }

  private BigDecimal closeness(BigDecimal difference, BigDecimal tolerance) {
    if (difference.signum() == 0) {
      return BigDecimal.ONE;
    }
    if (tolerance.signum() == 0 || difference.compareTo(tolerance) > 0) {
      return BigDecimal.ZERO;
    }
    return BigDecimal.ONE.subtract(difference.divide(tolerance, 8, RoundingMode.HALF_UP));
  }

  private BigDecimal closeness(long difference, int tolerance) {
    if (difference == 0) {
      return BigDecimal.ONE;
    }
    if (tolerance == 0 || difference > tolerance) {
      return BigDecimal.ZERO;
    }
    return BigDecimal.ONE.subtract(
        BigDecimal.valueOf(difference)
            .divide(BigDecimal.valueOf(tolerance), 8, RoundingMode.HALF_UP));
  }

  private boolean sameCurrency(MatchTransaction internal, MatchTransaction external) {
    return internal.currency().equals(external.currency());
  }

  private List<ScoreComponent> exactComponents() {
    return List.of(new ScoreComponent("EXACT_ID_AND_AMOUNT", ONE_HUNDRED, true));
  }

  private MatchingDecision decision(
      MatchingResultStatus status,
      UUID internalId,
      UUID externalId,
      BigDecimal confidence,
      String precedence,
      List<ScoreComponent> components,
      String reason) {
    return new MatchingDecision(
        status,
        internalId,
        externalId,
        confidence,
        new MatchingExplanation(precedence, components, reason));
  }

  private record Candidate(
      MatchTransaction internal,
      MatchTransaction external,
      BigDecimal confidence,
      List<ScoreComponent> components,
      String reason) {}
}
