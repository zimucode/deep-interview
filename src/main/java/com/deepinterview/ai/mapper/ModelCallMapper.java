package com.deepinterview.ai.mapper;

import com.deepinterview.ai.model.ModelCall;
import org.apache.ibatis.annotations.Insert;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;

@Mapper
public interface ModelCallMapper {

    @Insert("INSERT INTO model_call (user_id, session_id, purpose, provider, model, prompt_version, "
            + "request_tokens, response_tokens, latency_ms, status, error_message) "
            + "VALUES (#{userId}, #{sessionId}, #{purpose}, #{provider}, #{model}, #{promptVersion}, "
            + "#{requestTokens}, #{responseTokens}, #{latencyMs}, #{status}, #{errorMessage})")
    int insert(ModelCall call);

    @org.apache.ibatis.annotations.Select("SELECT COUNT(*) FROM model_call WHERE user_id = #{userId} "
            + "AND created_at > DATE_SUB(NOW(), INTERVAL #{minutes} MINUTE)")
    int countRecentByUser(@Param("userId") Long userId, @Param("minutes") int minutes);
}
