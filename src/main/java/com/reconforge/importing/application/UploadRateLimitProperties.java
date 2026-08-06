package com.reconforge.importing.application;

import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotNull;
import java.time.Duration;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.validation.annotation.Validated;

@ConfigurationProperties(prefix = "reconforge.upload-rate-limit")
@Validated
public record UploadRateLimitProperties(@Min(1) int maximumRequests, @NotNull Duration window) {}
