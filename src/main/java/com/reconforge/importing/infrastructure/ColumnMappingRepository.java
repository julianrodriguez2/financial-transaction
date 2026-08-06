package com.reconforge.importing.infrastructure;

import com.reconforge.importing.domain.ColumnMapping;
import com.reconforge.importing.domain.SourceType;
import java.util.Optional;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;

public interface ColumnMappingRepository extends JpaRepository<ColumnMapping, UUID> {

  Optional<ColumnMapping> findFirstByNameAndSourceTypeAndEnabledTrueOrderByMappingVersionDesc(
      String name, SourceType sourceType);
}
