package com.swu.smartgrade.report.infrastructure.client;

import com.swu.smartgrade.common.api.ApiResponse;
import org.springframework.cloud.openfeign.FeignClient;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;

import java.math.BigDecimal;

@FeignClient(name = "smartgrade-answer-service")
public interface BatchClient {
    @GetMapping("/internal/batches/{batchId}")
    ApiResponse<RemoteBatch> detail(@PathVariable String batchId);

    record RemoteBatch(
            String batchId,
            Long teacherId,
            String examName,
            String questionNo,
            String questionTitle,
            BigDecimal maxScore,
            BigDecimal baseScore
    ) {
    }
}
