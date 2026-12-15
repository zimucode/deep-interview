package com.deepinterview.resume.domain;

import com.fasterxml.jackson.annotation.JsonIgnoreProperties;
import com.fasterxml.jackson.annotation.JsonInclude;
import java.util.ArrayList;
import java.util.List;

/**
 * 简历的统一结构化内容（resume.v3），也是模型解析产出与前端表单共用的唯一契约。
 *
 * <p>固定字段：姓名、手机号、邮箱、出生日期、居住地、教育经历、工作经历（含实习）、
 * 项目经历、技能、证书；另附个人概要与「可能被追问的表述」供面试计划参考。
 * 不包含性别、照片、婚恋状况等与面试能力无关的信息。
 */
@JsonInclude(JsonInclude.Include.NON_NULL)
@JsonIgnoreProperties(ignoreUnknown = true)
public record ResumeContent(
        String schemaVersion,
        String name,
        String phone,
        String email,
        String birthDate,
        String location,
        List<Education> educations,
        List<WorkExperience> workExperiences,
        List<Project> projects,
        List<String> skills,
        List<Certificate> certificates,
        String summary,
        List<FollowupCandidate> followupCandidates) {

    public static final String SCHEMA_VERSION = "resume.v4";

    /**
     * 空白模板：新建版本时作为草稿初值，用户可直接编辑。
     */
    public static ResumeContent empty() {
        return new ResumeContent(SCHEMA_VERSION, null, null, null, null, null,
                new ArrayList<>(), new ArrayList<>(), new ArrayList<>(), new ArrayList<>(),
                new ArrayList<>(), null, new ArrayList<>());
    }

    /**
     * 把可能为 null 的集合统一成空列表，避免前端判空。
     * 兼容旧版草稿：缺少的字段自动补为空。
     */
    public ResumeContent normalized() {
        return new ResumeContent(
                schemaVersion == null ? SCHEMA_VERSION : schemaVersion,
                name,
                phone,
                email,
                birthDate,
                location,
                orEmpty(educations),
                orEmpty(workExperiences),
                orEmpty(projects),
                orEmpty(skills),
                orEmpty(certificates),
                summary,
                orEmpty(followupCandidates));
    }

    /**
     * 是否至少有一条可用的实质内容。
     */
    public boolean hasContent() {
        return notBlank(name) || notBlank(phone) || notBlank(email)
                || notBlank(birthDate) || notBlank(location)
                || notBlank(summary)
                || !educations.isEmpty()
                || !workExperiences.isEmpty()
                || !projects.isEmpty()
                || !skills.isEmpty()
                || !certificates.isEmpty();
    }

    private static boolean notBlank(String value) {
        return value != null && !value.isBlank();
    }

    private static <T> List<T> orEmpty(List<T> value) {
        if (value == null) {
            return new ArrayList<>();
        }
        List<T> copy = new ArrayList<>();
        for (T item : value) {
            if (item != null) {
                copy.add(item);
            }
        }
        return copy;
    }

    /**
     * 教育经历：学校 / 专业 / 时间 / 学历。
     */
    @JsonInclude(JsonInclude.Include.NON_NULL)
    @JsonIgnoreProperties(ignoreUnknown = true)
    public record Education(String school, String major, String period, String degree) {
    }

    /**
     * 工作经历（含实习）：公司 / 岗位 / 起止时间 / 描述。
     *
     * @param type FULL_TIME（正式工作）或 INTERNSHIP（实习）
     * @param description 工作或实习内容
     */
    @JsonInclude(JsonInclude.Include.NON_NULL)
    @JsonIgnoreProperties(ignoreUnknown = true)
    public record WorkExperience(
            String company,
            String position,
            String startDate,
            String endDate,
            String type,
            String description) {

        public static final String FULL_TIME = "FULL_TIME";
        public static final String INTERNSHIP = "INTERNSHIP";

        public WorkExperience {
            type = (type == null || type.isBlank()) ? FULL_TIME : type;
        }

        public boolean internship() {
            return INTERNSHIP.equalsIgnoreCase(type);
        }
    }

    /**
     * 项目经历。
     */
    @JsonInclude(JsonInclude.Include.NON_NULL)
    @JsonIgnoreProperties(ignoreUnknown = true)
    public record Project(
            String name,
            String role,
            String period,
            List<String> techStack,
            List<Duty> duties,
            List<Achievement> achievements) {

        public Project {
            techStack = techStack == null ? new ArrayList<>() : new ArrayList<>(techStack);
            List<Duty> copy = new ArrayList<>();
            if (duties != null) {
                for (Duty duty : duties) {
                    if (duty != null) {
                        copy.add(duty);
                    }
                }
            }
            duties = copy;
            achievements = achievements == null ? new ArrayList<>() : new ArrayList<>(achievements);
        }
    }

    /**
     * 量化成果。evidence 保留简历原文片段，方便用户核对 AI 是否编造。
     */
    @JsonInclude(JsonInclude.Include.NON_NULL)
    @JsonIgnoreProperties(ignoreUnknown = true)
    public record Achievement(String metric, String evidence) {
    }

    /**
     * 证书（含获奖、荣誉、职业资格）。
     */
    @JsonInclude(JsonInclude.Include.NON_NULL)
    @JsonIgnoreProperties(ignoreUnknown = true)
    public record Certificate(String name, String date, String description) {
    }

    /**
     * 可能被追问的表述，由解析阶段产出，直接喂给面试计划生成。
     */
    @JsonInclude(JsonInclude.Include.NON_NULL)
    @JsonIgnoreProperties(ignoreUnknown = true)
    public record FollowupCandidate(String statement, String reason) {
    }
}
