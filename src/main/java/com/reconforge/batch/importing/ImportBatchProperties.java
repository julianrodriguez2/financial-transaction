package com.reconforge.batch.importing;

import jakarta.validation.constraints.Min;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.validation.annotation.Validated;

@ConfigurationProperties(prefix = "reconforge.import-batch")
@Validated
public record ImportBatchProperties(
    @Min(1) int chunkSize, @Min(1) int retryLimit, @Min(1) int skipLimit) {}
