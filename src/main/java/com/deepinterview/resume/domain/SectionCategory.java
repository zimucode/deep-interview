package com.deepinterview.resume.domain;

/**
 * 简历章节类别。
 *
 * <p>由章节标题文本匹配得出，是「版面 → 语义」的桥接点：
 * 版面层只负责切出章节，类别识别靠标题关键词，两者都不需要模型。
 */
public enum SectionCategory {

    /** 教育背景。 */
    EDUCATION,

    /** 工作 / 实习经历。 */
    WORK,

    /** 实习经历。 */
    INTERNSHIP,

    /** 项目经历。 */
    PROJECT,

    /** 专业技能。 */
    SKILL,

    /** 自我评价 / 个人简介。 */
    SUMMARY,

    /** 获奖、证书、荣誉。 */
    AWARD,

    /** 联系方式与基本信息。 */
    CONTACT,

    /** 未识别到明确类别的章节。 */
    OTHER
}
