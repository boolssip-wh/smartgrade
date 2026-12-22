package com.swu.smartgrade.review.infrastructure.ai;

import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;

class CommentAiClientTest {
    @Test
    void promptRequiresQualitativeLengthFeedbackAndSubjectiveQuestionWording() {
        CommentAiClient client = new CommentAiClient(
                new ObjectMapper(), false, "", "", "", 30);

        assertThat(CommentAiClient.SYSTEM_PROMPT)
                .contains("不是作文", "作答内容长度合适", "字数偏少", "不得出现具体作答字数", "满分线");
        assertThat(client.userPrompt("作答长度评价：字数偏少。", null))
                .contains("不得补充具体字数或满分线");
        assertThat(client.userPrompt("作答长度评价：字数偏少。", "请写具体字数"))
                .contains("主观题作答而非作文", "不得出现具体字数");
    }
}
