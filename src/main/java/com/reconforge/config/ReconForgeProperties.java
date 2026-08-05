package com.reconforge.config;

import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.validation.annotation.Validated;

@ConfigurationProperties(prefix = "reconforge")
@Validated
public record ReconForgeProperties(@Valid Api api) {

  public record Api(@NotBlank String healthMessage) {}
}
