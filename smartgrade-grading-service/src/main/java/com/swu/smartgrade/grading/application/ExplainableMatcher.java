package com.swu.smartgrade.grading.application;

import com.swu.smartgrade.common.util.AnswerNormalizer;
import com.swu.smartgrade.grading.api.dto.HitView;
import com.swu.smartgrade.grading.api.dto.MatchResult;
import com.swu.smartgrade.grading.api.dto.RubricPoint;
import com.swu.smartgrade.grading.config.ScoringProperties;
import org.springframework.stereotype.Component;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

@Component
public class ExplainableMatcher {
    private final ScoringProperties properties;

    public ExplainableMatcher(ScoringProperties properties) {
        this.properties = properties;
    }

    public MatchResult match(String text, List<RubricPoint> points,
                             BigDecimal maxScore) {
        BigDecimal base = maxScore == null ? properties.getBaseScore() : properties.getBaseScore().min(maxScore);
        return match(text, points, maxScore, base);
    }

    public MatchResult match(String text, List<RubricPoint> points,
                             BigDecimal maxScore, BigDecimal baseScore) {
        // B3 参数读取点：初始分来自 batch 快照或 Nacos 默认值，教师现场可指出该值不是硬编码。
        BigDecimal initialScore = maxScore == null ? (baseScore == null ? properties.getBaseScore() : baseScore)
                : com.swu.smartgrade.common.util.ScorePolicy.baseScore(maxScore, baseScore);
        String safeText = text == null ? "" : text;
        if (safeText.isBlank()) {
            return new MatchResult(List.of(), BigDecimal.ZERO, BigDecimal.ZERO);
        }
        List<HitView> hits = new ArrayList<>();
        BigDecimal score = initialScore;
        BigDecimal confidenceTotal = BigDecimal.ZERO;
        for (RubricPoint point : points) {
            // 作答字数要点按“实际字数 ÷ 满分字数”比例计分；普通要点读取关键词/同义表达。
            ScoredHit scored = isWordCount(point.pointType())
                    ? checkWordCount(safeText, point)
                    : fullScoreHit(findHit(safeText, point), point);
            if (scored != null) {
                hits.add(scored.hit());
                score = score.add(scored.score());
                confidenceTotal = confidenceTotal.add(scored.hit().confidence());
            }
        }
        BigDecimal ceiling = maxScore == null ? score : maxScore;
        if (properties.isRoundToInteger()) {
            score = score.setScale(0, RoundingMode.HALF_UP);
            if (maxScore != null) {
                // 兼容历史小数满分：最终分仍为整数，且不能超过满分向下取整后的上限。
                score = score.min(maxScore.setScale(0, RoundingMode.FLOOR));
            }
        } else {
            score = score.min(ceiling).setScale(2, RoundingMode.HALF_UP);
        }
        BigDecimal confidence = points.isEmpty() ? BigDecimal.ZERO
                : confidenceTotal.divide(BigDecimal.valueOf(points.size()), 2, RoundingMode.HALF_UP);
        return new MatchResult(hits, score, confidence);
    }

    private ScoredHit fullScoreHit(HitView hit, RubricPoint point) {
        return hit == null ? null : new ScoredHit(hit, point.maxScore());
    }

    private HitView findHit(String text, RubricPoint point) {
        List<SearchTerm> terms = new ArrayList<>();
        if (point.keywords() != null) {
            point.keywords().stream().filter(this::present)
                    .forEach(item -> terms.add(new SearchTerm(item, "EXACT", new BigDecimal("0.99"))));
        }
        if (point.variants() != null) {
            point.variants().stream().filter(this::present)
                    .forEach(item -> terms.add(new SearchTerm(item, "VARIANT", new BigDecimal("0.92"))));
        }
        for (SearchTerm term : terms) {
            String normalizedTerm = AnswerNormalizer.normalize(term.text());
            int index = AnswerNormalizer.normalize(text).indexOf(normalizedTerm);
            if (index >= 0) {
                // Matching strips whitespace and folds full-width characters; map back to the original.
                int originalIndex = originalOffset(text, index);
                String sentence = sentenceAt(text, originalIndex);
                int sentenceStart = text.lastIndexOf(sentence, originalIndex);
                if (sentenceStart < 0) sentenceStart = text.indexOf(sentence);
                return new HitView(point.pointId(), point.pointName(), term.matchType(), sentence,
                        Math.max(0, sentenceStart), Math.max(0, sentenceStart) + sentence.length(),
                        term.confidence());
            }
        }
        return null;
    }

    private int originalOffset(String text, int normalizedOffset) {
        int normalizedLength = 0;
        for (int offset = 0; offset < text.length();) {
            int count = Character.charCount(text.codePointAt(offset));
            String piece = AnswerNormalizer.normalize(text.substring(offset, offset + count));
            if (normalizedLength + piece.length() > normalizedOffset) return offset;
            normalizedLength += piece.length();
            offset += count;
        }
        return Math.max(0, text.length() - 1);
    }

    private ScoredHit checkWordCount(String text, RubricPoint point) {
        int count = text.replaceAll("\\s+", "").length();
        if (count == 0) {
            return null;
        }
        int target = point.fullScoreWordCount() == null || point.fullScoreWordCount() < 1
                ? Math.max(1, properties.getDefaultFullScoreWordCount())
                : point.fullScoreWordCount();
        BigDecimal ratio = BigDecimal.valueOf(Math.min(count, target))
                .divide(BigDecimal.valueOf(target), 6, RoundingMode.HALF_UP);
        BigDecimal earned = point.maxScore().multiply(ratio).setScale(4, RoundingMode.HALF_UP);
        String evidence;
        if (count >= target) {
            evidence = "作答字数 " + count + " 字，达到 " + target + " 字满分线，获得该项 "
                    + earned.stripTrailingZeros().toPlainString() + " 分。";
        } else {
            evidence = "作答字数 " + count + " 字，未达到 " + target + " 字满分线，按比例获得 "
                    + earned.stripTrailingZeros().toPlainString() + "/"
                    + point.maxScore().stripTrailingZeros().toPlainString() + " 分。";
        }
        return new ScoredHit(new HitView(point.pointId(), point.pointName(), "WORD_COUNT",
                evidence, 0, text.length(), ratio.setScale(2, RoundingMode.HALF_UP)), earned);
    }

    private boolean isWordCount(String pointType) {
        String normalized = pointType == null ? "" : pointType.toUpperCase(Locale.ROOT);
        return "WORD_COUNT".equals(normalized) || "LENGTH_COVERAGE".equals(normalized);
    }

    private String sentenceAt(String text, int index) {
        int start = index;
        while (start > 0 && "。！？!?；;\n".indexOf(text.charAt(start - 1)) < 0) {
            start--;
        }
        int end = index;
        while (end < text.length() && "。！？!?；;\n".indexOf(text.charAt(end)) < 0) {
            end++;
        }
        if (end < text.length()) {
            end++;
        }
        return text.substring(Math.min(start, text.length()), Math.min(end, text.length())).trim();
    }

    private boolean present(String value) {
        return value != null && !value.isBlank();
    }

    private record SearchTerm(String text, String matchType, BigDecimal confidence) {
    }

    private record ScoredHit(HitView hit, BigDecimal score) {
    }
}
