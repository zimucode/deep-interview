package com.deepinterview.resume.service;

import com.deepinterview.ai.AiCallException;
import com.deepinterview.ai.AiClient;
import com.deepinterview.ai.AiPurpose;
import com.deepinterview.ai.AiRequest;
import com.deepinterview.ai.AiResponse;
import com.deepinterview.ai.ModelCallRecorder;
import com.deepinterview.ai.service.AiClientRouter;
import com.deepinterview.resume.domain.ResumeContent;
import com.deepinterview.resume.domain.ResumeSection;
import java.util.List;
import java.util.Locale;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;
import tools.jackson.core.JacksonException;
import tools.jackson.databind.ObjectMapper;

/**
 * 基于模型的简历解析。
 *
 * <p>流程：章节 → 提示词 → 模型 → JSON 提取 → 结构校验 → 证据校验。
 * 模型输出视为不可信：解析失败或没有实质内容都按调用失败处理，不落库。
 */
@Service
public class AiResumeParser implements ResumeParser {

    private static final Logger log = LoggerFactory.getLogger(AiResumeParser.class);

    private final AiClientRouter aiClientRouter;
    private final ModelCallRecorder recorder;
    private final ObjectMapper objectMapper;
    private final int maxChars;

    public AiResumeParser(AiClientRouter aiClientRouter, ModelCallRecorder recorder, ObjectMapper objectMapper,
                          @Value("${app.ai.max-resume-chars:20000}") int maxChars) {
        this.aiClientRouter = aiClientRouter;
        this.recorder = recorder;
        this.objectMapper = objectMapper;
        this.maxChars = maxChars;
    }

    @Override
    public ResumeContent parse(Long userId, List<ResumeSection> sections, String rawText) {
        AiClient aiClient = aiClientRouter.resolveForUser(userId);
        AiRequest request = AiRequest.of(
                ResumeParsePrompt.systemPrompt(),
                ResumeParsePrompt.userPrompt(sections, rawText, maxChars),
                AiPurpose.RESUME_PARSE,
                ResumeParsePrompt.PROMPT_VERSION);

        long start = System.currentTimeMillis();
        AiResponse response;
        try {
            response = aiClient.complete(request);
        } catch (AiCallException e) {
            recorder.recordFailure(userId, null, request, aiClient.providerName(), aiClient.modelName(),
                    System.currentTimeMillis() - start, e.getMessage());
            throw e;
        }
        recorder.recordSuccess(userId, null, request, response);

        ResumeContent content = readContent(response.content());
        if (content == null || !content.hasContent()) {
            throw new AiCallException("模型输出无法解析为有效的简历结构");
        }
        verifyEvidence(content, rawText);
        return content;
    }

    /**
     * 从模型输出里提取 JSON 并反序列化。
     */
    ResumeContent readContent(String text) {
        String json = extractJson(text);
        if (json == null) {
            return null;
        }
        try {
            return objectMapper.readValue(json, ResumeContent.class).normalized();
        } catch (JacksonException e) {
            log.warn("模型输出不是合法 JSON: {}", e.getMessage());
            return null;
        }
    }

    /**
     * 提取 JSON：兼容模型把 JSON 包在 ```json 代码块里或前后带说明文字的情况。
     */
    static String extractJson(String text) {
        if (text == null || text.isBlank()) {
            return null;
        }
        String value = text.strip();
        if (value.startsWith("```")) {
            int firstNewline = value.indexOf('\n');
            int lastFence = value.lastIndexOf("```");
            if (firstNewline > 0 && lastFence > firstNewline) {
                value = value.substring(firstNewline + 1, lastFence).strip();
            }
        }
        int start = value.indexOf('{');
        int end = value.lastIndexOf('}');
        if (start < 0 || end <= start) {
            return null;
        }
        return value.substring(start, end + 1);
    }

    /**
     * 证据校验：achievements 里的原文佐证必须真的出现在简历原文中，
     * 否则清空，避免模型编造引文。
     */
    void verifyEvidence(ResumeContent content, String rawText) {
        if (rawText == null || rawText.isBlank()) {
            return;
        }
        String normalizedRaw = normalize(rawText);
        for (ResumeContent.Project project : content.projects()) {
            List<ResumeContent.Achievement> verified = new java.util.ArrayList<>();
            for (ResumeContent.Achievement achievement : project.achievements()) {
                String evidence = achievement.evidence();
                if (evidence == null || evidence.isBlank()) {
                    verified.add(achievement);
                    continue;
                }
                if (!normalizedRaw.contains(normalize(evidence))) {
                    log.debug("证据未在原文中找到，已清空: {}", evidence);
                    continue;
                }
                verified.add(achievement);
            }
            project.achievements().clear();
            project.achievements().addAll(verified);
        }
    }

    /**
     * 归一化：去掉所有空白字符后再比较，避免换行与空格差异。
     */
    static String normalize(String text) {
        return text == null ? "" : text.replaceAll("\\s+", "").toLowerCase(Locale.ROOT);
    }
}
