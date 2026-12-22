package com.swu.smartgrade.report.application;

import com.swu.smartgrade.report.infrastructure.client.ReviewClient;
import org.junit.jupiter.api.Test;

import java.math.BigDecimal;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;

class ScoreBandDefinitionTest {
    private static final BigDecimal MAX_20 = new BigDecimal("20");
    private static final BigDecimal EXCELLENT = new BigDecimal("0.85");
    private static final BigDecimal GOOD = new BigDecimal("0.70");
    private static final BigDecimal PASS = new BigDecimal("0.60");

    @Test
    void convertsRateThresholdsToIntegerScoreRangesForTwentyPointQuestion() {
        assertThat(ReportApplicationService.scoreRange(MAX_20, EXCELLENT, null))
                .isEqualTo("≥17分");
        assertThat(ReportApplicationService.scoreRange(MAX_20, GOOD, EXCELLENT))
                .isEqualTo("14–16分");
        assertThat(ReportApplicationService.scoreRange(MAX_20, PASS, GOOD))
                .isEqualTo("12–13分");
        assertThat(ReportApplicationService.scoreRange(MAX_20, null, PASS))
                .isEqualTo("0–11分");
    }

    @Test
    void convertsThresholdsForHundredPointQuestion() {
        BigDecimal max100 = new BigDecimal("100");
        assertThat(ReportApplicationService.scoreRange(max100, EXCELLENT, null))
                .isEqualTo("≥85分");
        assertThat(ReportApplicationService.scoreRange(max100, GOOD, EXCELLENT))
                .isEqualTo("70–84分");
    }

    @Test
    void countsReviewedAnswersAtOrAboveAndBelowRequiredWordCount() {
        List<ReviewClient.FinalizedScore> scores = List.of(
                new ReviewClient.FinalizedScore("A1", "2026100", new BigDecimal("18"), MAX_20, 250),
                new ReviewClient.FinalizedScore("A2", "2026101", new BigDecimal("17"), MAX_20, 200),
                new ReviewClient.FinalizedScore("A3", "2026102", new BigDecimal("15"), MAX_20, 199),
                new ReviewClient.FinalizedScore("A4", "2026103", new BigDecimal("13"), MAX_20, 120)
        );

        var insight = ReportApplicationService.wordCountInsight(scores, 200);

        assertThat(insight.requiredWordCount()).isEqualTo(200);
        assertThat(insight.reachedCount()).isEqualTo(2);
        assertThat(insight.reachedRate()).isEqualTo(0.5);
        assertThat(insight.belowCount()).isEqualTo(2);
        assertThat(insight.belowRate()).isEqualTo(0.5);
    }

    @Test
    void reportsNoWordCountLineWhenRubricDoesNotDefineOne() {
        var insight = ReportApplicationService.wordCountInsight(List.of(), null);

        assertThat(insight.requiredWordCount()).isNull();
        assertThat(insight.reachedCount()).isZero();
        assertThat(insight.belowCount()).isZero();
    }
}
