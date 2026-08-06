package com.reconforge.matching.infrastructure;

import com.reconforge.matching.domain.MatchingRuleSnapshot;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;

public interface MatchingRuleSnapshotRepository extends JpaRepository<MatchingRuleSnapshot, UUID> {}
