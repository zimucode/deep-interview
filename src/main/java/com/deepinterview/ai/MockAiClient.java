package com.deepinterview.ai;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.function.Consumer;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.stereotype.Component;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.ObjectMapper;

/**
 * Mock 模型：按 {@link AiPurpose} 返回固定的合法结构，用于无密钥演示与自动化测试。
 *
 * <p>RESUME_PARSE 仍返回原来的 resume.v4 示例；PLAN / EVALUATION / INTERVIEWER
 * 返回模拟面试对应的 JSON 或文本。评估结果可以用回答里的固定词触发不同分支
 * （「不完整」「不会」「跑题」「越界」「辱骂」），供自动化测试覆盖规则。
 */
@Component
@ConditionalOnProperty(name = "app.ai.mode", havingValue = "mock")
public class MockAiClient implements AiClient {

    private static final String MOCK_CONTENT = """
            {
              "schemaVersion": "resume.v4",
              "name": "张三",
              "phone": "13800138000",
              "email": "zhangsan@example.com",
              "birthDate": "2003-01",
              "location": "浙江杭州",
              "educations": [
                {"school": "示例大学", "major": "软件工程", "period": "2021.09-2025.06", "degree": "本科"}
              ],
              "workExperiences": [
                {
                  "company": "示例科技有限公司",
                  "position": "Java 后端开发实习生",
                  "startDate": "2024-07",
                  "endDate": "2024-09",
                  "type": "INTERNSHIP",
                  "description": "参与订单接口的开发与性能优化"
                }
              ],
              "projects": [
                {
                  "name": "示例项目",
                  "role": "后端负责人",
                  "period": "2025.01-2025.09",
                  "techStack": ["Spring Boot", "MySQL"],
                  "duties": [
                    {"title": "核心链路设计", "detail": "负责核心链路的设计与实现。"}
                  ],
                  "achievements": [
                    {"metric": "接口 P99 从 800ms 降到 120ms", "evidence": null}
                  ]
                }
              ],
              "skills": ["Java", "Spring Boot", "MySQL", "Redis"],
              "certificates": [
                {"name": "示例竞赛省赛二等奖", "date": "2024", "description": null}
              ],
              "summary": "Mock 模式返回的示例简历摘要。",
              "followupCandidates": [
                {"statement": "示例项目中的性能优化结论", "reason": "缺少压测口径说明"}
              ]
            }
            """;

    private static final Pattern PLAN_INPUT = Pattern.compile(
            "<plan_input>(.*?)</plan_input>", Pattern.DOTALL);
    private static final Pattern EVAL_CONTEXT = Pattern.compile(
            "<eval_context>(.*?)</eval_context>", Pattern.DOTALL);
    private static final Pattern ANSWER_BLOCK = Pattern.compile(
            "<answer>(.*?)</answer>", Pattern.DOTALL);

    private final ObjectMapper objectMapper = new ObjectMapper();

    @Override
    public AiResponse complete(AiRequest request) {
        return switch (request.purpose()) {
            case PLAN -> new AiResponse(planJson(request.userPrompt()), "mock-model", "mock", 100, 200, 12L);
            case EVALUATION -> new AiResponse(
                    evaluationJson(request.userPrompt()), "mock-model", "mock", 100, 200, 12L);
            case INTERVIEWER -> new AiResponse(
                    "Mock 面试官：" + actionOf(request.userPrompt()) + "，请继续说明你的思路。",
                    "mock-model", "mock", 100, 120, 12L);
            default -> new AiResponse(MOCK_CONTENT, "mock-model", "mock", 100, 200, 12L);
        };
    }

    @Override
    public AiResponse stream(AiRequest request, Consumer<String> onDelta) {
        AiResponse response = complete(request);
        String content = response.content() == null ? "" : response.content();
        int step = 12;
        for (int i = 0; i < content.length(); i += step) {
            if (onDelta != null) {
                onDelta.accept(content.substring(i, Math.min(content.length(), i + step)));
            }
        }
        return response;
    }

    private String planJson(String userPrompt) {
        JsonNode input = readBlock(PLAN_INPUT, userPrompt);
        if (input == null) {
            return "{\"items\":[]}";
        }
        int questionCount = intValue(input, "questionCount", 8);
        int basic = intValue(input, "basic", 4);
        int project = intValue(input, "project", 3);
        int scenario = intValue(input, "scenario", 1);
        int concurrency = intValue(input, "concurrency", 0);
        int baseDifficulty = intValue(input, "baseDifficulty", 3);
        List<String> anchors = new ArrayList<>();
        JsonNode anchorNode = input.get("resumeAnchors");
        if (anchorNode != null && anchorNode.isArray()) {
            for (JsonNode node : anchorNode) {
                String anchor = node.asText();
                if (anchor != null && !anchor.isBlank()) {
                    anchors.add(anchor);
                }
            }
        }
        // 服务端计划输入与三个配比数字一致；若模型给出非法配比，不做强行纠错，交给校验层。
        List<Map<String, Object>> items = new ArrayList<>();
        String[] basicModules = {"JAVA_BASIC", "COLLECTION", "JVM", "SPRING", "MYSQL"};
        for (int i = 0; i < basic; i++) {
            items.add(item(basicModules[i % basicModules.length], basicModules[i % basicModules.length] + " 知识点",
                    "TECH_TOPIC", null, baseDifficulty));
        }
        for (int i = 0; i < project; i++) {
            String anchor = anchors.isEmpty() ? "项目经历" : anchors.get(i % anchors.size());
            items.add(item("PROJECT", "项目经历-" + (i + 1), "RESUME_PROJECT", anchor, baseDifficulty));
        }
        for (int i = 0; i < scenario; i++) {
            items.add(item("SCENARIO", "场景题-" + (i + 1), "SCENARIO", null, baseDifficulty));
        }
        for (int i = 0; i < concurrency; i++) {
            items.add(item("CONCURRENCY", "并发编程-" + (i + 1), "SCENARIO", null, baseDifficulty));
        }
        return writeJson(Map.of("items", items));
    }

    private Map<String, Object> item(String module, String knowledgePoint, String sourceType,
                                     String sourceRef, int difficulty) {
        Map<String, Object> item = new LinkedHashMap<>();
        item.put("module", module);
        item.put("knowledgePoint", knowledgePoint);
        item.put("questionIntent", "考察 " + knowledgePoint);
        item.put("difficulty", difficulty);
        item.put("allowFollowUp", true);
        item.put("maxFollowUp", 3);
        item.put("followUpPool", List.of("深入原理", "边界场景"));
        item.put("estimateMinutes", 3);
        item.put("sourceType", sourceType);
        item.put("sourceRef", sourceRef);
        item.put("rubric", Map.of(
                "corePoints", List.of("能说清核心概念", "能说明实际做法"),
                "extraPoints", List.of("能补充边界或量化经验")));
        return item;
    }

    private String evaluationJson(String userPrompt) {
        JsonNode context = readBlock(EVAL_CONTEXT, userPrompt);
        String answer = extract(ANSWER_BLOCK, userPrompt);
        if (answer == null) {
            answer = "";
        }
        int turnSeq = context == null ? 0 : intValue(context, "answerTurnSeq", 0);
        String direction = "NONE";
        String action = "NEXT";
        String severity = "NONE";
        int score = 4;
        boolean dontKnow = false;
        boolean offTopic = false;
        if (answer.contains("辱骂") || answer.contains("SEVERE")) {
            score = 1;
            action = "END";
            severity = "SEVERE";
        } else if (answer.contains("不会")) {
            score = 1;
            action = "NEXT";
            dontKnow = true;
        } else if (answer.contains("跑题")) {
            score = 1;
            action = "NEXT";
            offTopic = true;
        } else if (answer.contains("越界")) {
            score = 2;
            action = "FOLLOW_UP";
            direction = "OUT_OF_POOL";
        } else if (answer.contains("不完整") || answer.contains("追问")) {
            score = 2;
            action = "FOLLOW_UP";
            direction = firstPoolDirection(context);
        }
        Map<String, Object> conduct = new LinkedHashMap<>();
        conduct.put("severity", severity);
        conduct.put("reason", "SEVERE".equals(severity) ? "辱骂面试官" : null);
        conduct.put("evidenceTurnSeq", "SEVERE".equals(severity) ? turnSeq : null);
        conduct.put("quote", "SEVERE".equals(severity) ? answer : null);

        Map<String, Object> signals = new LinkedHashMap<>();
        signals.put("dontKnow", dontKnow);
        signals.put("offTopic", offTopic);
        List<Map<String, Object>> evidence = new ArrayList<>();
        if (!answer.isBlank()) {
            Map<String, Object> e = new LinkedHashMap<>();
            e.put("turnSeq", turnSeq);
            e.put("quote", answer.length() > 500 ? answer.substring(0, 500) : answer);
            evidence.add(e);
        }
        Map<String, Object> result = new LinkedHashMap<>();
        result.put("score", score);
        result.put("suggestedAction", action);
        result.put("suggestedDirection", direction);
        result.put("signals", signals);
        result.put("evidence", evidence);
        result.put("conduct", conduct);
        return writeJson(result);
    }

    private String firstPoolDirection(JsonNode context) {
        if (context == null) {
            return "NONE";
        }
        JsonNode pool = context.get("followUpPool");
        if (pool != null && pool.isArray() && pool.size() > 0) {
            String value = pool.get(0).asText();
            if (value != null && !value.isBlank()) {
                return value;
            }
        }
        return "NONE";
    }

    private String actionOf(String userPrompt) {
        String action = extract(Pattern.compile("<action>(.*?)</action>", Pattern.DOTALL), userPrompt);
        return action == null ? "继续" : action;
    }

    private JsonNode readBlock(Pattern pattern, String text) {
        String raw = extract(pattern, text);
        if (raw == null || raw.isBlank()) {
            return null;
        }
        try {
            return objectMapper.readTree(raw);
        } catch (RuntimeException e) {
            return null;
        }
    }

    private String extract(Pattern pattern, String text) {
        if (text == null) {
            return null;
        }
        Matcher matcher = pattern.matcher(text);
        return matcher.find() ? matcher.group(1) : null;
    }

    private int intValue(JsonNode node, String field, int defaultValue) {
        if (node == null) {
            return defaultValue;
        }
        JsonNode value = node.get(field);
        return value == null ? defaultValue : value.asInt();
    }

    private String writeJson(Object value) {
        try {
            return objectMapper.writeValueAsString(value);
        } catch (RuntimeException e) {
            throw new IllegalStateException("Mock JSON 序列化失败", e);
        }
    }

    @Override
    public String modelName() {
        return "mock-model";
    }

    @Override
    public String providerName() {
        return "mock";
    }
}
