package com.reconforge.matching.infrastructure;

import com.reconforge.matching.domain.MatchingRule;
import jakarta.persistence.LockModeType;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface MatchingRuleRepository extends JpaRepository<MatchingRule, UUID> {

  List<MatchingRule> findAllByEnabledTrueOrderByNameAsc();

  @Lock(LockModeType.PESSIMISTIC_WRITE)
  @Query("select rule from MatchingRule rule where rule.id = :id")
  Optional<MatchingRule> findByIdForUpdate(@Param("id") UUID id);
}
