package com.swu.smartgrade.review.api.dto;

import java.math.BigDecimal;
import java.util.List;

public record ResultSummary(
        List<FinalizedScore> finalScores,
        List<PointMissCount> pointMissCounts,
        List<PointMissRate> pointMissRates,
        Integer requiredWordCount
) {
    public record FinalizedScore(String answerId, String studentNo, BigDecimal finalScore,
                                 BigDecimal maxScore, int characterCount) {
        public FinalizedScore(String answerId, String studentNo, BigDecimal finalScore, BigDecimal maxScore) {
            this(answerId, studentNo, finalScore, maxScore, 0);
        }
    }

    public record PointMissCount(String pointId, String pointName, long missCount) {
    }

    public record PointMissRate(String pointId, String pointName, double missRate) {
    }
}
