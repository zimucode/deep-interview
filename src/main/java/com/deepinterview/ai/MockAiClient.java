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

    private static final Pattern REPORT_ANSWERS_BLOCK = Pattern.compile(
            "<answers>(.*?)</answers>", Pattern.DOTALL);

    private static final Pattern REPORT_PER_QUESTION_BLOCK = Pattern.compile(
            "<per_question>(.*?)</per_question>", Pattern.DOTALL);

    private static final Pattern REPORT_BATCH_BLOCK = Pattern.compile(
            "<batch>(.*?)</batch>", Pattern.DOTALL);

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
            case REPORT -> new AiResponse(
                    reportJson(request.userPrompt()),
                    "mock-model", "mock", 100, 200, 12L);
            case CONFIG_TEST -> new AiResponse("ok", "mock-model", "mock", 20, 1, 12L);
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
        List<JsonNode> pool = new ArrayList<>();
        JsonNode poolNode = input.get("candidatePool");
        if (poolNode != null && poolNode.isArray()) {
            for (JsonNode node : poolNode) {
                pool.add(node);
            }
        }
        String[] basicModules = {"JAVA_BASIC", "COLLECTION", "JVM", "SPRING", "MYSQL"};
        for (int i = 0; i < basic; i++) {
            if (!pool.isEmpty()) {
                // 有候选池时在池内选题，输出稳定编码（interview.plan.v2）。
                JsonNode node = pool.get(i % pool.size());
                Map<String, Object> item = item(node.path("module").asText("JAVA_BASIC"),
                        node.path("name").asText("知识点"), "TECH_TOPIC", null, baseDifficulty);
                item.put("knowledgePointCode", node.path("code").asText());
                items.add(item);
            } else {
                items.add(item(basicModules[i % basicModules.length], basicModules[i % basicModules.length] + " 知识点",
                        "TECH_TOPIC", null, baseDifficulty));
            }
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
        result.put("rubricHits", mockRubricHits(context, answer, dontKnow || offTopic || "SEVERE".equals(severity)));
        return writeJson(result);
    }

    /**
     * Mock 逐点命中：默认第一条命中（quote 取回答前 500 字）、其余未命中；
     * 不会/跑题/严重行为 → 全部未命中；corePoints 为空 → 空数组。
     */
    private List<Map<String, Object>> mockRubricHits(JsonNode context, String answer, boolean allMiss) {
        List<Map<String, Object>> hits = new ArrayList<>();
        if (context == null) {
            return hits;
        }
        JsonNode rubric = context.get("rubric");
        JsonNode corePoints = rubric == null ? null : rubric.get("corePoints");
        if (corePoints == null || !corePoints.isArray()) {
            return hits;
        }
        String quote = answer.length() > 500 ? answer.substring(0, 500) : answer;
        boolean first = true;
        for (JsonNode point : corePoints) {
            boolean hit = !allMiss && first && !answer.isBlank();
            Map<String, Object> item = new LinkedHashMap<>();
            item.put("point", point.asText());
            item.put("hit", hit);
            item.put("quote", hit ? quote : null);
            hits.add(item);
            first = false;
        }
        return hits;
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

    /**
     * Mock 报告输出：逐题分析与整体汇总两种结构。
     *
     * <p>逐题分析引用 answers 里的真实回答原文，汇总沿用逐题分析里的引用，
     * 保证服务端的「引用必须能在候选人原话中找到」校验可以通过。
     */
    private String reportJson(String userPrompt) {
        String batch = extract(REPORT_BATCH_BLOCK, userPrompt);
        if (batch != null) {
            return mockQuestionBatch(batch);
        }
        String perQuestion = extract(REPORT_PER_QUESTION_BLOCK, userPrompt);
        if (perQuestion != null) {
            return mockSummary(perQuestion);
        }
        return mockQuestionAnalysis(userPrompt);
    }

    /**
     * Mock 批量表达：按输入 seq 一一对应输出，gaps 直接取 missedPoints。
     */
    private String mockQuestionBatch(String batchJson) {
        List<Map<String, Object>> items = new ArrayList<>();
        JsonNode parsed = readJson(batchJson);
        if (parsed != null && parsed.isArray()) {
            for (JsonNode question : parsed) {
                boolean dontKnow = question.path("dontKnow").asBoolean(false);
                List<String> missed = new ArrayList<>();
                JsonNode missedNode = question.get("missedPoints");
                if (missedNode != null && missedNode.isArray()) {
                    for (JsonNode point : missedNode) {
                        missed.add(point.asText(""));
                        if (missed.size() >= 2) {
                            break;
                        }
                    }
                }
                JsonNode hitNode = question.get("hitPoints");
                boolean hasHit = hitNode != null && hitNode.isArray() && !hitNode.isEmpty();
                Map<String, Object> item = new LinkedHashMap<>();
                item.put("planItemSeq", question.path("seq").asInt());
                item.put("answerSummary", dontKnow
                        ? "候选人表示不会本题。"
                        : "候选人回答了本题要点，评分点覆盖不完整。");
                item.put("strengths", hasHit ? List.of("能答出命中的评分点") : List.of());
                item.put("gaps", missed);
                item.put("logicIssues", List.of());
                item.put("improvement", "补齐遗漏评分点，并说明取舍理由。");
                items.add(item);
            }
        }
        return writeJson(Map.of("items", items));
    }

    private String mockQuestionAnalysis(String userPrompt) {
        JsonNode answers = readBlock(REPORT_ANSWERS_BLOCK, userPrompt);
        List<Map<String, Object>> evidence = new ArrayList<>();
        String answerSummary = "候选人作答内容有限，未形成完整结论。";
        if (answers != null && answers.isArray() && !answers.isEmpty()) {
            JsonNode first = answers.get(0);
            String content = first.path("content").asText("");
            Map<String, Object> item = new LinkedHashMap<>();
            item.put("turnSeq", first.path("turnSeq").asInt());
            item.put("quote", quoteOf(content));
            evidence.add(item);
            answerSummary = "候选人回答要点：" + quoteOf(content, 60);
        }
        Map<String, Object> result = new LinkedHashMap<>();
        result.put("answerSummary", answerSummary);
        result.put("strengths", List.of("能给出主要结论"));
        result.put("gaps", List.of("缺少边界条件与量化数据"));
        result.put("logicIssues", List.of());
        result.put("improvement", "补充边界情况与取舍理由。");
        result.put("evidence", evidence);
        return writeJson(result);
    }

    private String mockSummary(String perQuestionJson) {
        List<Map<String, Object>> evidences = new ArrayList<>();
        JsonNode parsed = readJson(perQuestionJson);
        if (parsed != null && parsed.isArray()) {
            for (JsonNode item : parsed) {
                JsonNode list = item.get("evidence");
                if (list == null || !list.isArray()) {
                    continue;
                }
                for (JsonNode evidence : list) {
                    Map<String, Object> entry = new LinkedHashMap<>();
                    entry.put("turnSeq", evidence.path("turnSeq").asInt());
                    entry.put("quote", evidence.path("quote").asText(""));
                    evidences.add(entry);
                }
            }
        }
        List<Map<String, Object>> technicalEvidence = evidences.isEmpty()
                ? List.of()
                : List.of(evidences.get(0));
        List<Map<String, Object>> softEvidence = evidences.size() >= 2
                ? List.of(evidences.get(0), evidences.get(1))
                : technicalEvidence;

        Map<String, Object> technical = new LinkedHashMap<>();
        technical.put("dimension", "技术正确性");
        technical.put("score", 3);
        technical.put("description", "主流程描述基本正确，边界条件与取舍说明不足。");
        technical.put("evidence", technicalEvidence);

        Map<String, Object> softSkill = new LinkedHashMap<>();
        softSkill.put("dimension", "表达条理");
        softSkill.put("observation", "回答能先给结论，再补充原因。");
        softSkill.put("evidence", softEvidence);

        Map<String, Object> result = new LinkedHashMap<>();
        result.put("summary", "本场面试覆盖了主要知识点，深度与项目细节仍需加强。");
        result.put("technical", List.of(technical));
        result.put("softSkills", List.of(softSkill));
        result.put("improvements", List.of(
                Map.of("title", "补充边界与取舍", "suggestion", "每题准备一个边界场景和一个取舍理由。"),
                Map.of("title", "用数据说明成果", "suggestion", "用指标说明优化前后的差异。")));
        return writeJson(result);
    }

    /**
     * 引用候选人回答原文的前若干字，保证服务端证据校验能通过。
     */
    private String quoteOf(String content) {
        return quoteOf(content, 40);
    }

    private String quoteOf(String content, int maxLength) {
        if (content == null) {
            return "";
        }
        String value = content.strip();
        if (value.isEmpty()) {
            return "";
        }
        return value.length() > maxLength ? value.substring(0, maxLength) : value;
    }

    private JsonNode readJson(String text) {
        if (text == null || text.isBlank()) {
            return null;
        }
        try {
            return objectMapper.readTree(text);
        } catch (RuntimeException e) {
            return null;
        }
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
