package com.swu.smartgrade.report.infrastructure.client;

import com.swu.smartgrade.common.api.ApiResponse;
import org.springframework.cloud.openfeign.FeignClient;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;

import java.util.List;

@FeignClient(name = "smartgrade-rubric-service")
public interface RubricClient {
    @GetMapping("/internal/rubrics/batches/{batchId}/current")
    ApiResponse<RemoteRubric> current(@PathVariable String batchId);

    record RemoteRubric(List<RemotePoint> points) {
    }

    record RemotePoint(String pointType, Integer fullScoreWordCount) {
    }
}
