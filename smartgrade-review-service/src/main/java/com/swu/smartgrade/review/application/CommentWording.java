package com.swu.smartgrade.review.application;

import com.swu.smartgrade.review.domain.HitEvidence;

import java.util.List;
import java.util.Locale;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * 将评分证据转换成适合主观题评语的自然语言，并清理模型偶尔照抄的字数阈值。
 */
final class CommentWording {
    static final String LENGTH_OK = "作答内容长度合适";
    static final String LENGTH_SHORT = "字数偏少";

    private static final Pattern SUB_CLAUSE = Pattern.compile("[^，,。！？；\\n]+[，,。！？；\\n]?");
    private static final Pattern NUMBER_WITH_CHARACTER = Pattern.compile(
            "[0-9０-９]+(?:\\.[0-9０-９]+)?\\s*(?:个)?\\s*[字詞词]");
    private static final Pattern ESSAY_WORDING = Pattern.compile(
            "这篇作文|这篇文章|本篇作文|本篇文章|作文题|文章写作|作文写作|写作|作文|文章|习作");

    private CommentWording() {
    }

    static boolean isLengthEvidence(HitEvidence evidence) {
        String type = normalized(evidence.getMatchType());
        String sentence = evidence.getSentence() == null ? "" : evidence.getSentence();
        return "WORD_COUNT".equals(type)
                || "LENGTH".equals(type)
                || "LENGTH_COVERAGE".equals(type)
                || sentence.contains("作答字数")
                || sentence.contains("作文字数")
                || sentence.contains("作答覆盖率");
    }

    static String lengthFeedback(List<HitEvidence> evidence) {
        for (HitEvidence item : evidence) {
            if (!isLengthEvidence(item)) {
                continue;
            }
            String sentence = item.getSentence() == null ? "" : item.getSentence();
            boolean wordCountEvidence = sentence.contains("作答字数") || sentence.contains("作文字数")
                    || "WORD_COUNT".equals(normalized(item.getMatchType()));
            if (!wordCountEvidence) {
                continue;
            }
            boolean reached = sentence.contains("达到") && !sentence.contains("未达到");
            return reached ? LENGTH_OK : LENGTH_SHORT;
        }
        return "";
    }

    static String lengthSentence(String feedback) {
        if (LENGTH_OK.equals(feedback)) {
            return "作答内容长度合适，观点展开较充分。";
        }
        if (LENGTH_SHORT.equals(feedback)) {
            return "字数偏少，部分观点还可以进一步展开。";
        }
        return "";
    }

    static String polish(String comment, String lengthFeedback) {
        if (comment == null || comment.isBlank()) {
            return "";
        }
        String normalized = ESSAY_WORDING.matcher(comment)
                .replaceAll(match -> switch (match.group()) {
                    case "这篇作文", "这篇文章", "本篇作文", "本篇文章" -> "这份作答";
                    case "作文题" -> "主观题";
                    case "文章写作", "作文写作", "写作" -> "作答";
                    default -> "作答内容";
                });
        Matcher matcher = SUB_CLAUSE.matcher(normalized);
        StringBuilder polished = new StringBuilder();
        boolean replacedLengthClause = false;
        while (matcher.find()) {
            String clause = matcher.group();
            String replacement = rigidLengthReplacement(clause, lengthFeedback);
            if (replacement == null) {
                polished.append(clause);
                continue;
            }
            if (!replacedLengthClause) {
                polished.append(replacement);
                replacedLengthClause = true;
                char delimiter = delimiter(clause);
                if (delimiter != 0) {
                    polished.append(delimiter);
                }
                continue;
            }
            char delimiter = delimiter(clause);
            if (isSentenceEnding(delimiter) && polished.length() > 0
                    && isComma(polished.charAt(polished.length() - 1))) {
                polished.setCharAt(polished.length() - 1, delimiter);
            }
        }
        return polished.toString()
                .replace("作答字数偏少", "字数偏少")
                .replace("作答内容篇幅偏少", "字数偏少")
                .replaceAll("[ \\t]{2,}", " ")
                .trim();
    }

    private static String rigidLengthReplacement(String clause, String lengthFeedback) {
        boolean containsLengthNumber = NUMBER_WITH_CHARACTER.matcher(clause).find();
        boolean mentionsThreshold = clause.contains("满分线") || clause.contains("字数要求");
        boolean rigidLengthAssessment = mentionsLength(clause)
                && (containsAny(clause, "低于", "未达", "不达标", "偏少", "不足", "较少", "略少",
                        "达到", "达标", "合格", "合适", "充足", "充分", "超过")
                || containsLengthNumber);
        if (!containsLengthNumber && !mentionsThreshold && !rigidLengthAssessment) {
            return null;
        }
        if (LENGTH_OK.equals(lengthFeedback)) {
            return LENGTH_OK;
        }
        if (LENGTH_SHORT.equals(lengthFeedback)) {
            return LENGTH_SHORT;
        }
        if (containsAny(clause, "低于", "未达", "不达标", "偏少", "不足", "较少", "略少")) {
            return LENGTH_SHORT;
        }
        if (containsAny(clause, "达到", "达标", "合格", "合适", "充足", "充分", "超过")) {
            return LENGTH_OK;
        }
        return "作答内容可以结合要点进一步展开";
    }

    private static boolean mentionsLength(String clause) {
        return containsAny(clause, "字数", "篇幅", "作答内容长度", "全文", "覆盖率");
    }

    private static boolean containsAny(String value, String... candidates) {
        for (String candidate : candidates) {
            if (value.contains(candidate)) {
                return true;
            }
        }
        return false;
    }

    private static char delimiter(String clause) {
        if (clause.isEmpty()) {
            return 0;
        }
        char last = clause.charAt(clause.length() - 1);
        return "，,。！？；\n".indexOf(last) >= 0 ? last : 0;
    }

    private static boolean isSentenceEnding(char value) {
        return "。！？；\n".indexOf(value) >= 0;
    }

    private static boolean isComma(char value) {
        return value == '，' || value == ',';
    }

    private static String normalized(String value) {
        return value == null ? "" : value.trim().toUpperCase(Locale.ROOT);
    }
}
