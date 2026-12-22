package com.swu.smartgrade.report.api.dto;

public record ScoreBand(
        String key,
        String label,
        String rateRange,
        String scoreRange,
        long count,
        double percentage
) {
}
