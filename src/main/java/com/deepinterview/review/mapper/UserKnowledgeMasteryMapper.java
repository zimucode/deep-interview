package com.deepinterview.review.mapper;

import java.time.LocalDateTime;
import java.util.List;
import org.apache.ibatis.annotations.Insert;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;
import org.apache.ibatis.annotations.Select;
import org.apache.ibatis.annotations.Update;

/**
 * 用户掌握度 Mapper。upsert 由服务层 select-then-insert/update 完成（兼容 H2）。
 */
@Mapper
public interface UserKnowledgeMasteryMapper {

    String COLUMNS = "id, user_id, knowledge_node_id, level, evidence_count, session_count, "
            + "last_session_id, last_assessed_at, updated_at";

    @Select("SELECT " + COLUMNS + " FROM user_knowledge_mastery "
            + "WHERE user_id = #{userId} AND knowledge_node_id = #{nodeId}")
    UserKnowledgeMasteryRecord findByUserAndNode(@Param("userId") Long userId,
                                                 @Param("nodeId") Long nodeId);

    @Select("SELECT " + COLUMNS + " FROM user_knowledge_mastery WHERE user_id = #{userId}")
    List<UserKnowledgeMasteryRecord> listByUserId(@Param("userId") Long userId);

    @Insert("INSERT INTO user_knowledge_mastery (user_id, knowledge_node_id, level, "
            + "evidence_count, session_count, last_session_id, last_assessed_at) VALUES "
            + "(#{userId}, #{knowledgeNodeId}, #{level}, #{evidenceCount}, #{sessionCount}, "
            + "#{lastSessionId}, #{lastAssessedAt})")
    int insert(UserKnowledgeMasteryRecord record);

    @Update("UPDATE user_knowledge_mastery SET level = #{level}, evidence_count = #{evidenceCount}, "
            + "session_count = #{sessionCount}, last_session_id = #{lastSessionId}, "
            + "last_assessed_at = #{lastAssessedAt}, updated_at = #{updatedAt} "
            + "WHERE user_id = #{userId} AND knowledge_node_id = #{knowledgeNodeId}")
    int updateByUserAndNode(UserKnowledgeMasteryRecord record);
}