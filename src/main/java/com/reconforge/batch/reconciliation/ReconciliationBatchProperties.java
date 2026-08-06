package com.reconforge.batch.reconciliation;

import jakarta.validation.constraints.Min;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.validation.annotation.Validated;

@ConfigurationProperties(prefix = "reconforge.reconciliation-batch")
@Validated
public record ReconciliationBatchProperties(@Min(1) int chunkSize, @Min(1) int retryLimit) {}
