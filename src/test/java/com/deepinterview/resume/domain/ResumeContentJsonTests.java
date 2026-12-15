package com.deepinterview.resume.domain;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.Test;
import tools.jackson.databind.ObjectMapper;

class ResumeContentJsonTests {

    private final ObjectMapper objectMapper = new ObjectMapper();

    @Test
    void serializesEmptyContent() {
        String json = objectMapper.writeValueAsString(ResumeContent.empty());
        System.out.println("EMPTY JSON = " + json);
        assertThat(json).contains("schemaVersion");
    }

    @Test
    void deserializesSkills() {
        String json = """
                {"schemaVersion":"resume.v1","summary":"3 年经验","skills":["Java","Spring Boot"],
                "projects":[{"name":"订单中心","role":"负责人","duties":["负责主流程"],
                "achievements":[{"metric":"P99 800ms→120ms","evidence":"原文"}]}],
                "workExperiences":[],"educations":[],
                "followupCandidates":[{"statement":"QPS 提升 3 倍","reason":"缺少压测口径"}]}
                """;
        ResumeContent content = objectMapper.readValue(json, ResumeContent.class);
        System.out.println("PARSED = " + content);
        assertThat(content.skills()).containsExactly("Java", "Spring Boot");
        assertThat(content.projects()).hasSize(1);
        assertThat(content.projects().get(0).achievements().get(0).metric()).isEqualTo("P99 800ms→120ms");
        assertThat(content.followupCandidates().get(0).statement()).isEqualTo("QPS 提升 3 倍");
    }

    @Test
    void deserializesLegacyStringDutiesIntoTitledDuties() {
        String json = """
                {"schemaVersion":"resume.v3","projects":[
                  {"name":"项目","duties":["架构设计：拆分为 flowsvr 与 worker 两个模块","负责接口开发"]}
                ]}
                """;
        ResumeContent content = objectMapper.readValue(json, ResumeContent.class);
        var duties = content.projects().get(0).duties();
        assertThat(duties).hasSize(2);
        assertThat(duties.get(0).title()).isEqualTo("架构设计");
        assertThat(duties.get(0).detail()).startsWith("拆分为");
        assertThat(duties.get(1).title()).isEmpty();
        assertThat(duties.get(1).detail()).isEqualTo("负责接口开发");
    }

    @Test
    void deserializesAndSerializesTitledDutiesAsObjects() {
        String json = """
                {"schemaVersion":"resume.v4","projects":[
                  {"name":"项目","duties":[
                    {"title":"数据库表设计","detail":"设计任务信息表、任务配置表、任务位置表"},
                    {"title":"架构设计","detail":"拆分为 flowsvr 与 worker 两个模块"}
                  ]}
                ]}
                """;
        ResumeContent content = objectMapper.readValue(json, ResumeContent.class);
        var duty = content.projects().get(0).duties().get(0);
        assertThat(duty.title()).isEqualTo("数据库表设计");
        assertThat(duty.detail()).isEqualTo("设计任务信息表、任务配置表、任务位置表");

        String written = objectMapper.writeValueAsString(content);
        assertThat(written).contains("\"title\":\"数据库表设计\"")
                .contains("\"detail\":\"设计任务信息表、任务配置表、任务位置表\"");
    }
}
