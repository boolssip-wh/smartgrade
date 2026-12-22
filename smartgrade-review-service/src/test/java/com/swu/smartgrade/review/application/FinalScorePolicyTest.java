package com.swu.smartgrade.review.application;

import com.swu.smartgrade.common.api.BusinessException;
import org.junit.jupiter.api.Test;

import java.math.BigDecimal;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatCode;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class FinalScorePolicyTest {
    @Test
    void acceptsWholeScoresIncludingDecimalStorageForm() {
        assertThatCode(() -> ReviewApplicationService.requireWholeScore(
                new BigDecimal("8"), "最终分")).doesNotThrowAnyException();
        assertThatCode(() -> ReviewApplicationService.requireWholeScore(
                new BigDecimal("8.00"), "最终分")).doesNotThrowAnyException();
    }

    @Test
    void rejectsFractionalFinalScoresWithRoundingExplanation() {
        assertThatThrownBy(() -> ReviewApplicationService.requireWholeScore(
                new BigDecimal("8.25"), "最终分"))
                .isInstanceOf(BusinessException.class)
                .hasMessageContaining("须为整数")
                .hasMessageContaining("四舍五入取整");
    }

    @Test
    void readsRequiredWordCountFromStoredLengthEvidence() {
        assertThat(ReviewApplicationService.wordCountLine(
                "作答字数 164 字，未达到 200 字满分线，按比例获得 0.82/1 分。"))
                .isEqualTo(200);
        assertThat(ReviewApplicationService.wordCountLine(
                "作答字数 251 字，达到 180 字满分线，获得该项 10 分。"))
                .isEqualTo(180);
    }
}
