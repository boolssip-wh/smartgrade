package com.swu.smartgrade.report.api.dto;

public record WordCountInsight(
        Integer requiredWordCount,
        long reachedCount,
        double reachedRate,
        long belowCount,
        double belowRate
) {
}
