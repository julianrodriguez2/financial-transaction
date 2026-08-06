package com.reconforge.matching.domain;

import java.math.BigDecimal;

public record ScoreComponent(String criterion, BigDecimal awardedPoints, boolean matched) {}
