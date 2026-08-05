package com.reconforge.user.application;

import org.springframework.boot.context.properties.ConfigurationProperties;

@ConfigurationProperties(prefix = "reconforge.local-seed")
public record LocalSeedProperties(
    boolean enabled,
    String adminEmail,
    String adminPassword,
    String analystEmail,
    String analystPassword) {}
