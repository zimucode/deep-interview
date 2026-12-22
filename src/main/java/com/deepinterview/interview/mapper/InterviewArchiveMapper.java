package com.deepinterview.interview.mapper;

import java.util.List;
import org.apache.ibatis.annotations.Delete;
import org.apache.ibatis.annotations.Insert;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;
import org.apache.ibatis.annotations.Select;
import org.apache.ibatis.annotations.Update;

/**
 * 面试结束后写入 MySQL 的归档 Mapper；活动态不读写这里。
 */
@Mapper
public interface InterviewArchiveMapper {

    String SESSION_COLUMNS = "id, user_id, resume_id, skill_tree_id, direction, difficulty, status, phase, budget_json, "
            + "started_at, ended_at, elapsed_seconds, main_asked, followup_used, hint_used, "
            + "model_call_count, token_used, end_reason, created_at, updated_at, resume_snapshot_json";

    String PLAN_ITEM_COLUMNS = "id, session_id, seq, phase, source_type, source_ref, goal, rubric_json, "
            + "expected_seconds, max_followups, status, module, knowledge_point, knowledge_node_id, difficulty, "
            + "allow_follow_up, follow_up_pool_json";

    String TURN_COLUMNS = "id, session_id, plan_item_id, seq, role, turn_type, content, "
            + "client_message_id, created_at, followup_direction";

    String EVALUATION_COLUMNS = "id, session_id, turn_id, plan_item_id, hit_points_json, missed_points_json, "
            + "evidence_json, signals_json, suggested_action, followup_intent, schema_version, created_at, "
            + "score, action_taken";

    @Select("SELECT " + SESSION_COLUMNS + " FROM interview_session WHERE id = #{id} AND user_id = #{userId}")
    InterviewSessionRecord findSessionByIdAndUserId(@Param("id") Long id, @Param("userId") Long userId);

    @Select("SELECT " + SESSION_COLUMNS + " FROM interview_session WHERE id = #{id}")
    InterviewSessionRecord findSessionById(@Param("id") Long id);

    @Select("SELECT " + SESSION_COLUMNS
            + " FROM interview_session WHERE user_id = #{userId} ORDER BY created_at DESC, id DESC")
    List<InterviewSessionRecord> findSessionsByUserId(@Param("userId") Long userId);

    @Insert("INSERT INTO interview_session "
            + "(id, user_id, resume_id, skill_tree_id, resume_snapshot_json, direction, difficulty, duration_minutes, "
            + "status, phase, budget_json, started_at, ended_at, main_asked, followup_used, hint_used, "
            + "model_call_count, token_used, end_reason, processing, version, created_at, updated_at, "
            + "elapsed_seconds) VALUES "
            + "(#{id}, #{userId}, #{resumeId}, #{skillTreeId}, #{resumeSnapshotJson}, #{direction}, #{difficulty}, NULL, "
            + "#{status}, #{phase}, #{budgetJson}, #{startedAt}, #{endedAt}, #{mainAsked}, #{followupUsed}, "
            + "#{hintUsed}, #{modelCallCount}, #{tokenUsed}, #{endReason}, 0, 0, #{createdAt}, "
            + "#{updatedAt}, #{elapsedSeconds})")
    int insertSession(InterviewSessionRecord record);

    @Insert("INSERT INTO interview_plan_item "
            + "(session_id, seq, phase, source_type, source_ref, goal, rubric_json, expected_seconds, "
            + "max_followups, status, module, knowledge_point, knowledge_node_id, difficulty, allow_follow_up, "
            + "follow_up_pool_json) VALUES "
            + "(#{sessionId}, #{seq}, #{phase}, #{sourceType}, #{sourceRef}, #{goal}, #{rubricJson}, "
            + "#{expectedSeconds}, #{maxFollowups}, #{status}, #{module}, #{knowledgePoint}, "
            + "#{knowledgeNodeId}, #{difficulty}, #{allowFollowUp}, #{followUpPoolJson})")
    int insertPlanItem(InterviewPlanItemRecord record);

    @Insert("INSERT INTO interview_turn "
            + "(session_id, plan_item_id, seq, role, turn_type, content, client_message_id, created_at, "
            + "followup_direction) VALUES "
            + "(#{sessionId}, #{planItemId}, #{seq}, #{role}, #{turnType}, #{content}, "
            + "#{clientMessageId}, #{createdAt}, #{followupDirection})")
    int insertTurn(InterviewTurnRecord record);

    @Insert("INSERT INTO turn_evaluation "
            + "(session_id, turn_id, plan_item_id, hit_points_json, missed_points_json, evidence_json, "
            + "signals_json, suggested_action, followup_intent, schema_version, created_at, score, "
            + "action_taken) VALUES "
            + "(#{sessionId}, #{turnId}, #{planItemId}, #{hitPointsJson}, #{missedPointsJson}, "
            + "#{evidenceJson}, #{signalsJson}, #{suggestedAction}, #{followupIntent}, "
            + "#{schemaVersion}, #{createdAt}, #{score}, #{actionTaken})")
    int insertEvaluation(TurnEvaluationRecord record);

    @Select("SELECT LAST_INSERT_ID()")
    Long lastInsertId();

    @Select("SELECT " + PLAN_ITEM_COLUMNS + " FROM interview_plan_item WHERE session_id = #{sessionId} "
            + "ORDER BY seq ASC")
    List<InterviewPlanItemRecord> findPlanItemsBySessionId(@Param("sessionId") Long sessionId);

    @Select("SELECT " + TURN_COLUMNS + " FROM interview_turn WHERE session_id = #{sessionId} "
            + "ORDER BY seq ASC")
    List<InterviewTurnRecord> findTurnsBySessionId(@Param("sessionId") Long sessionId);

    @Select("SELECT " + EVALUATION_COLUMNS + " FROM turn_evaluation WHERE session_id = #{sessionId} "
            + "ORDER BY id ASC")
    List<TurnEvaluationRecord> findEvaluationsBySessionId(@Param("sessionId") Long sessionId);

    /**
     * 已归档的会话 id（用于报告模块补偿扫描：找出还没有报告的面试）。
     */
    @Select("SELECT id FROM interview_session WHERE status = 'FINISHED' ORDER BY id ASC")
    List<Long> findArchivedSessionIds();

    @Select("SELECT COALESCE(MAX(id), 0) FROM interview_session")
    long maxSessionId();

    @Update("UPDATE model_call SET session_id = NULL WHERE session_id = #{sessionId}")
    int clearModelCallSession(@Param("sessionId") Long sessionId);

    @Delete("DELETE FROM interview_session WHERE id = #{id} AND user_id = #{userId}")
    int deleteSessionByIdAndUserId(@Param("id") Long id, @Param("userId") Long userId);
}
