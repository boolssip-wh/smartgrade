package com.swu.smartgrade.review.application;

import com.swu.smartgrade.review.domain.HitEvidence;
import org.junit.jupiter.api.Test;

import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;

class CommentWordingTest {
    @Test
    void convertsWordCountEvidenceIntoQualitativeFeedback() {
        HitEvidence full = evidence("WORD_COUNT",
                "作答字数 206 字，达到 200 字满分线，获得该项 1 分。");
        HitEvidence shortAnswer = evidence("WORD_COUNT",
                "作答字数 166 字，未达到 200 字满分线，按比例获得 0.83/1 分。");

        assertThat(CommentWording.lengthFeedback(List.of(full))).isEqualTo("作答内容长度合适");
        assertThat(CommentWording.lengthFeedback(List.of(shortAnswer))).isEqualTo("字数偏少");
        assertThat(CommentWording.lengthSentence("作答内容长度合适"))
                .isEqualTo("作答内容长度合适，观点展开较充分。");
        assertThat(CommentWording.lengthSentence("字数偏少"))
                .isEqualTo("字数偏少，部分观点还可以进一步展开。");
    }

    @Test
    void removesExactCountsThresholdsAndEssayWordingFromGeneratedComments() {
        String comment = "该生紧扣核心要求展开。作文字数166字，略低于180字满分线，影响了表达的充分性；"
                + "建议今后适当拓展实践细节。整体完成度高，体现扎实的价值认同与行动自觉。";

        String polished = CommentWording.polish(comment, "字数偏少");

        assertThat(polished).contains("字数偏少，影响了表达的充分性；建议今后适当拓展实践细节")
                .doesNotContain("166", "180", "满分线", "作文");
        assertThat(CommentWording.polish("这篇作文结构清晰，文章写作态度认真。", "作答内容长度合适"))
                .isEqualTo("这份作答结构清晰，作答态度认真。");
        assertThat(CommentWording.polish("作答内容不够充分，缺少实践细节。", ""))
                .isEqualTo("作答内容不够充分，缺少实践细节。");
    }

    @Test
    void replacesFullScoreWordCountSentenceWithNaturalLengthComment() {
        String polished = CommentWording.polish(
                "作答内容具体。作文字数206字，达到180字满分线，内容较充实。建议补充一个实践细节。",
                "作答内容长度合适");

        assertThat(polished).contains("作答内容长度合适，内容较充实")
                .doesNotContain("206", "180", "满分线", "作文");
    }

    private HitEvidence evidence(String matchType, String sentence) {
        HitEvidence evidence = new HitEvidence();
        evidence.setPointName("作答字数");
        evidence.setMatchType(matchType);
        evidence.setSentence(sentence);
        return evidence;
    }
}
