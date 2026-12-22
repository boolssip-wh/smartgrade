package com.swu.smartgrade.review.infrastructure.ai;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.node.ArrayNode;
import com.fasterxml.jackson.databind.node.ObjectNode;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;

/**
 * AI 评语客户端：只根据评分证据生成两条可编辑草稿；未配置或超时则回退本地模板，
 * 不会阻断教师定分。所有结果都保留教师确认权。
 */
@Component
public class CommentAiClient {
    private static final Logger log = LoggerFactory.getLogger(CommentAiClient.class);
    static final String SYSTEM_PROMPT = """
            你是高校主观题阅卷的评语助手。教师保留最终判断权。
            评语对象是主观题作答，不是作文。统一使用“作答”“回答”“作答内容”等表述，不得使用“作文”“文章”“写作”“习作”。
            根据评分证据生成两条可直接编辑的中文评语草稿；先概括有证据支持的内容表现，再自然指出一至两个具体改进方向，语气客观、温和，不套用生硬模板。如教师提供口述要求，应在不改变分数、证据和下列规则的前提下落实这些要求。
            涉及作答长度时只能作定性评价：达到要求可写“作答内容长度合适”“篇幅适当、展开较充分”等；未达到要求直接写“字数偏少”“作答内容还可进一步展开”等。不得出现具体作答字数、目标字数、满分线、比例、扣分数值，也不得写“多少字低于多少字”之类的表述。
            材料中的“作答长度评价”已经是面向评语的定性结论，应自然融入句子，不要解释评分公式。
            不得编造未提供的命中证据；不得改变分数；不得使用侮辱、歧视或确定性人格评价。
            两条草稿应有明显表达差异，篇幅精炼；如教师提供口述要求，优先落实其中的语气、重点和篇幅要求。
            只返回 JSON：{"comments":["第一条","第二条"]}，不要输出 Markdown。
            """;

    private final ObjectMapper objectMapper;
    private final String baseUrl;
    private final String model;
    private final String apiKey;
    private final boolean enabled;
    private final int timeoutSeconds;

    public CommentAiClient(
            ObjectMapper objectMapper,
            @Value("${app.ai-comment.enabled:true}") boolean enabled,
            @Value("${app.ai-comment.base-url:}") String baseUrl,
            @Value("${app.ai-comment.model:}") String model,
            @Value("${app.ai-comment.api-key:}") String apiKey,
            @Value("${app.ai-comment.timeout-seconds:30}") int timeoutSeconds) {
        this.objectMapper = objectMapper;
        this.enabled = enabled;
        this.baseUrl = baseUrl;
        this.model = model;
        this.apiKey = apiKey;
        this.timeoutSeconds = timeoutSeconds;
    }

    public Optional<List<String>> generate(String evidenceContext, String teacherInstruction) {
        // 未配置模型时不伪造 AI 结果，返回空给应用服务回退模板。
        if (!configured()) {
            return Optional.empty();
        }
        try {
            // 证据和教师口述要求一起作为用户消息；系统提示约束不得改写分数或编造证据。
            ObjectNode payload = objectMapper.createObjectNode();
            payload.put("model", model.trim());
            payload.put("temperature", 0.35);
            payload.put("max_tokens", 600);
            ArrayNode messages = payload.putArray("messages");
            messages.addObject().put("role", "system").put("content", SYSTEM_PROMPT);
            messages.addObject().put("role", "user").put("content", userPrompt(
                    evidenceContext, teacherInstruction));

            HttpRequest request = HttpRequest.newBuilder()
                    .uri(URI.create(endpoint(baseUrl)))
                    .timeout(Duration.ofSeconds(Math.max(5, timeoutSeconds)))
                    .header("Authorization", "Bearer " + apiKey.trim())
                    .header("Content-Type", "application/json")
                    .POST(HttpRequest.BodyPublishers.ofString(
                            objectMapper.writeValueAsString(payload), StandardCharsets.UTF_8))
                    .build();
            HttpResponse<String> response = HttpClient.newBuilder()
                    .connectTimeout(Duration.ofSeconds(10))
                    .build()
                    .send(request, HttpResponse.BodyHandlers.ofString(StandardCharsets.UTF_8));
            if (response.statusCode() < 200 || response.statusCode() >= 300) {
                throw new IllegalStateException("评语模型返回 HTTP " + response.statusCode());
            }
            return Optional.of(parse(response.body()));
        } catch (InterruptedException ex) {
            Thread.currentThread().interrupt();
            log.warn("AI 评语请求被中断");
            return Optional.empty();
        } catch (Exception ex) {
            // D3/C3 容错：AI 超时或接口异常只降级模板，不影响教师继续复核。
            log.warn("AI 评语不可用，回退本地模板: {}", ex.getMessage());
            return Optional.empty();
        }
    }

    public boolean configured() {
        return enabled && baseUrl != null && !baseUrl.isBlank()
                && model != null && !model.isBlank()
                && apiKey != null && !apiKey.isBlank();
    }

    String userPrompt(String evidenceContext, String teacherInstruction) {
        String base = "评分与证据材料：\n" + evidenceContext
                + "\n\n请生成两条 80 至 220 字的中文评语草稿。";
        if (teacherInstruction == null || teacherInstruction.isBlank()) {
            return base + "\n保持客观、具体、温和，指出一个可改进方向；如材料含作答长度评价，应自然融入，不得补充具体字数或满分线。";
        }
        return base + "\n\n教师语音生成要求：\n" + teacherInstruction.trim()
                + "\n仍须遵守：这是主观题作答而非作文；长度评价只作定性表述，不得出现具体字数、目标字数、满分线或扣分数值。";
    }

    private List<String> parse(String body) throws Exception {
        // 只接受约定 JSON 且至少两条有效草稿，避免把模型解释文字直接展示给学生/教师。
        JsonNode root = objectMapper.readTree(body);
        JsonNode contentNode = root.path("choices").path(0).path("message").path("content");
        String content = contentNode.isTextual() ? contentNode.asText() : joinParts(contentNode);
        int start = content.indexOf('{');
        int end = content.lastIndexOf('}');
        if (start < 0 || end <= start) {
            throw new IllegalStateException("评语模型未返回约定 JSON");
        }
        JsonNode parsed = objectMapper.readTree(content.substring(start, end + 1));
        JsonNode comments = parsed.path("comments");
        if (!comments.isArray()) {
            throw new IllegalStateException("评语模型未返回 comments 数组");
        }
        List<String> result = new ArrayList<>();
        for (JsonNode comment : comments) {
            String text = comment.asText("").trim();
            if (!text.isBlank() && text.length() <= 800) {
                result.add(text);
            }
        }
        if (result.size() < 2) {
            throw new IllegalStateException("评语模型返回内容不足两条");
        }
        return List.of(result.get(0), result.get(1));
    }

    private String joinParts(JsonNode contentNode) {
        if (!contentNode.isArray()) {
            return contentNode.toString();
        }
        StringBuilder result = new StringBuilder();
        for (JsonNode part : contentNode) {
            result.append(part.path("text").asText(""));
        }
        return result.toString();
    }

    private String endpoint(String value) {
        String trimmed = value.trim().replaceAll("/+$", "");
        return trimmed.endsWith("/chat/completions") ? trimmed : trimmed + "/chat/completions";
    }
}
