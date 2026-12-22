package com.deepinterview.review.mapper;

import com.deepinterview.review.domain.KnowledgeAssessmentView;
import java.util.List;
import org.apache.ibatis.annotations.Delete;
import org.apache.ibatis.annotations.Insert;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;
import org.apache.ibatis.annotations.Select;

/**
 * 单场单题知识证据 Mapper。证据随报告级联删除（fk_ra_report）。
 */
@Mapper
public interface KnowledgeAssessmentMapper {

    String COLUMNS = "id, report_id, session_id, plan_item_id, knowledge_node_id, outcome, "
            + "difficulty, followup_count, hint_used, rubric_hit_rate, gaps_json, evidence_json, created_at";

    String VIEW_COLUMNS = "a.id, a.report_id, a.session_id, a.plan_item_id, p.seq AS plan_item_seq, "
            + "a.knowledge_node_id, n.code AS node_code, n.name AS node_name, a.outcome, a.difficulty, "
            + "a.followup_count, a.hint_used, a.rubric_hit_rate, a.gaps_json, a.evidence_json, a.created_at";

    @Insert("INSERT INTO report_knowledge_assessment (report_id, session_id, plan_item_id, "
            + "knowledge_node_id, outcome, difficulty, followup_count, hint_used, rubric_hit_rate, "
            + "gaps_json, evidence_json) VALUES (#{reportId}, #{sessionId}, #{planItemId}, "
            + "#{knowledgeNodeId}, #{outcome}, #{difficulty}, #{followupCount}, #{hintUsed}, "
            + "#{rubricHitRate}, #{gapsJson}, #{evidenceJson})")
    int insert(KnowledgeAssessmentRecord record);

    @Delete("DELETE FROM report_knowledge_assessment WHERE session_id = #{sessionId}")
    int deleteBySessionId(@Param("sessionId") Long sessionId);

    @Select("SELECT " + COLUMNS + " FROM report_knowledge_assessment "
            + "WHERE session_id = #{sessionId} ORDER BY plan_item_id ASC")
    List<KnowledgeAssessmentRecord> findBySessionId(@Param("sessionId") Long sessionId);

    @Select("SELECT DISTINCT knowledge_node_id FROM report_knowledge_assessment "
            + "WHERE session_id = #{sessionId}")
    List<Long> findNodeIdsBySessionId(@Param("sessionId") Long sessionId);

    /** 本人某节点的有效证据（排除 UNASSESSED），按时间顺序，供掌握度重算。 */
    @Select("SELECT a.id, a.report_id, a.session_id, a.plan_item_id, a.knowledge_node_id, "
            + "a.outcome, a.difficulty, a.followup_count, a.hint_used, a.rubric_hit_rate, "
            + "a.gaps_json, a.evidence_json, a.created_at FROM report_knowledge_assessment a "
            + "JOIN report r ON a.report_id = r.id "
            + "WHERE r.user_id = #{userId} AND a.knowledge_node_id = #{nodeId} "
            + "AND a.outcome <> 'UNASSESSED' ORDER BY a.id ASC")
    List<KnowledgeAssessmentRecord> findAssessedByUserAndNode(@Param("userId") Long userId,
                                                              @Param("nodeId") Long nodeId);

    @Select("SELECT " + VIEW_COLUMNS + " FROM report_knowledge_assessment a "
            + "JOIN knowledge_node n ON a.knowledge_node_id = n.id "
            + "LEFT JOIN interview_plan_item p ON a.plan_item_id = p.id "
            + "WHERE a.session_id = #{sessionId} ORDER BY p.seq ASC, a.id ASC")
    List<KnowledgeAssessmentView> findViewsBySessionId(@Param("sessionId") Long sessionId);

    @Select("SELECT " + VIEW_COLUMNS + " FROM report_knowledge_assessment a "
            + "JOIN knowledge_node n ON a.knowledge_node_id = n.id "
            + "LEFT JOIN interview_plan_item p ON a.plan_item_id = p.id "
            + "JOIN report r ON a.report_id = r.id "
            + "WHERE r.user_id = #{userId} AND a.knowledge_node_id = #{nodeId} ORDER BY a.id DESC")
    List<KnowledgeAssessmentView> findViewsByUserAndNode(@Param("userId") Long userId,
                                                         @Param("nodeId") Long nodeId);
}