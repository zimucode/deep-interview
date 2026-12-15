package com.deepinterview.resume.service;

import com.deepinterview.resume.domain.Resume;
import com.deepinterview.resume.domain.ResumeContent;
import com.deepinterview.resume.domain.ResumeSection;
import com.deepinterview.resume.domain.ResumeStatus;
import com.deepinterview.resume.mapper.ResumeMapper;
import java.util.List;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.scheduling.annotation.Async;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;
import tools.jackson.core.JacksonException;
import tools.jackson.databind.ObjectMapper;

/**
 * 简历 AI 解析的异步任务。
 *
 * <p>失败时不会清空内容：如果规则预填的结果还在，就保留它并提示 AI 失败；
 * 只有连预填内容都没有时才标记为 PARSE_FAILED。
 */
@Component
public class ResumeParseJob {

    private static final Logger log = LoggerFactory.getLogger(ResumeParseJob.class);

    private final ResumeMapper resumeMapper;
    private final ResumeParser resumeParser;
    private final ObjectMapper objectMapper;

    public ResumeParseJob(ResumeMapper resumeMapper, ResumeParser resumeParser, ObjectMapper objectMapper) {
        this.resumeMapper = resumeMapper;
        this.resumeParser = resumeParser;
        this.objectMapper = objectMapper;
    }

    @Async("resumeParseExecutor")
    @Transactional
    public void parse(Long userId, Long resumeId) {
        Resume resume = resumeMapper.findByIdAndUserId(resumeId, userId);
        if (resume == null) {
            log.warn("简历不存在，放弃解析: id={} user={}", resumeId, userId);
            return;
        }
        List<ResumeSection> sections = ResumeSections.read(resume.sectionsJson(), objectMapper);
        try {
            ResumeContent content = resumeParser.parse(userId, sections, resume.rawText());
            String json = objectMapper.writeValueAsString(content.normalized());
            resumeMapper.updateParseResult(resumeId, userId, json, ResumeStatus.DRAFT, null);
            log.info("简历 AI 解析完成: resumeId={} userId={}", resumeId, userId);
        } catch (RuntimeException e) {
            log.warn("简历 AI 解析失败: resumeId={} userId={} error={}", resumeId, userId, e.getMessage());
            String message = "AI 解析失败：" + e.getMessage();
            boolean hasContent = hasContent(resume.draftJson());
            resumeMapper.updateParseResult(resumeId, userId, resume.draftJson(),
                    hasContent ? ResumeStatus.DRAFT : ResumeStatus.PARSE_FAILED,
                    hasContent ? message + "（已保留自动识别结果）" : message);
        }
    }

    private boolean hasContent(String draftJson) {
        if (draftJson == null || draftJson.isBlank()) {
            return false;
        }
        try {
            ResumeContent content = objectMapper.readValue(draftJson, ResumeContent.class);
            return content.hasContent();
        } catch (JacksonException e) {
            return false;
        }
    }
}
