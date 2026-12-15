package com.deepinterview.resume.service;

import com.deepinterview.resume.domain.ResumeContent;
import com.deepinterview.resume.domain.ResumeSection;
import java.util.List;

/**
 * 简历解析：把简历内容变成结构化草稿。
 *
 * <p>业务层只依赖这个接口，真实实现走模型，Mock 实现走固定数据。
 */
public interface ResumeParser {

    /**
     * 解析简历。
     *
     * @param userId   当前用户，用于记录模型调用
     * @param sections 已切分出的章节；粘贴文本的场景可以为空
     * @param rawText  简历原文，用于证据核对
     */
    ResumeContent parse(Long userId, List<ResumeSection> sections, String rawText);
}
