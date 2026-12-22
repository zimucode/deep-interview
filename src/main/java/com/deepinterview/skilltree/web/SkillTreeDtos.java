package com.deepinterview.skilltree.web;

import java.util.List;
import java.util.Map;
import tools.jackson.databind.JsonNode;

/**
 * 知识树接口 DTO。attrs 按 schema_json 定义的动态字段透传给前端渲染。
 */
public final class SkillTreeDtos {

    private SkillTreeDtos() {
    }

    public record TreeSummaryView(
            Long id,
            String name,
            String direction,
            String level,
            String source,
            String status,
            int moduleCount,
            int leafCount) {
    }

    public record TreeDetailView(
            Long id,
            String name,
            String direction,
            String level,
            String source,
            String status,
            JsonNode schema,
            List<ModuleView> modules) {
    }

    public record ModuleView(
            Long id,
            String code,
            String name,
            List<NodeView> nodes) {
    }

    public record NodeView(
            Long id,
            String code,
            String name,
            List<String> aliases,
            Map<String, Object> attrs) {
    }
}
