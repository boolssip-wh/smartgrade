package com.swu.smartgrade.answer.api.dto;

import java.util.List;

public record ValidationView(
        List<String> duplicates,
        List<String> blank,
        List<String> corrupted,
        List<RejectedFile> rejected,
        String status
) {
    public record RejectedFile(String file, String studentNo, String reason) {
    }
}
