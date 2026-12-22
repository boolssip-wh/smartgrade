package com.swu.smartgrade.answer.api.dto;

import java.math.BigDecimal;
import java.time.OffsetDateTime;

public record BatchDetailView(
        String batchId,
        String examName,
        String questionNo,
        String questionTitle,
        String questionText,
        String referenceAnswer,
        BigDecimal maxScore,
        String status,
        OffsetDateTime createdAt,
        ProgressView progress,
        BatchView batch,
        Integer rubricVersion,
        BigDecimal baseScore
) {
}
