package com.deepinterview.ai.mapper;

import java.time.LocalDateTime;
import java.util.List;
import org.apache.ibatis.annotations.Delete;
import org.apache.ibatis.annotations.Insert;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;
import org.apache.ibatis.annotations.Select;
import org.apache.ibatis.annotations.Update;

/**
 * 个人模型接入配置的 MyBatis Mapper。
 *
 * <p>所有查询都带 user_id 限定，避免跨用户访问；is_active 的唯一性由服务层
 * 在事务内先锁 app_user 行，再清空本人其他行的方式保证。
 */
@Mapper
public interface AiProviderMapper {

    String COLUMNS = "id, user_id, provider, base_url, model, encrypted_api_key, status, "
            + "last_tested_at, is_active, created_at, updated_at";

    @Select("SELECT " + COLUMNS + " FROM user_ai_provider WHERE user_id = #{userId} "
            + "ORDER BY updated_at DESC, id DESC")
    List<AiProviderRecord> findByUserId(@Param("userId") Long userId);

    @Select("SELECT " + COLUMNS + " FROM user_ai_provider "
            + "WHERE user_id = #{userId} AND provider = #{provider}")
    AiProviderRecord findByUserAndProvider(@Param("userId") Long userId,
                                           @Param("provider") String provider);

    @Select("SELECT " + COLUMNS + " FROM user_ai_provider "
            + "WHERE user_id = #{userId} AND is_active = 1 LIMIT 1")
    AiProviderRecord findActiveByUserId(@Param("userId") Long userId);

    /**
     * 删除默认配置后，从剩余配置里挑选「最近更新」的一条顺延为默认。
     */
    @Select("SELECT " + COLUMNS + " FROM user_ai_provider WHERE user_id = #{userId} "
            + "ORDER BY updated_at DESC, id DESC LIMIT 1")
    AiProviderRecord findLatestByUserId(@Param("userId") Long userId);

    /**
     * 锁定用户行，串行化同一用户的默认配置切换与删除顺延。
     */
    @Select("SELECT id FROM app_user WHERE id = #{userId} FOR UPDATE")
    Long lockUser(@Param("userId") Long userId);

    @Insert("INSERT INTO user_ai_provider (user_id, provider, base_url, model, encrypted_api_key, "
            + "status, last_tested_at, is_active, created_at, updated_at) VALUES ("
            + "#{userId}, #{provider}, #{baseUrl}, #{model}, #{encryptedApiKey}, #{status}, "
            + "NULL, #{active}, #{createdAt}, #{updatedAt})")
    int insert(@Param("userId") Long userId,
               @Param("provider") String provider,
               @Param("baseUrl") String baseUrl,
               @Param("model") String model,
               @Param("encryptedApiKey") String encryptedApiKey,
               @Param("status") String status,
               @Param("active") boolean active,
               @Param("createdAt") LocalDateTime createdAt,
               @Param("updatedAt") LocalDateTime updatedAt);

    /**
     * 编辑配置：保留默认标记；保存后需要重新测试。
     */
    @Update("UPDATE user_ai_provider SET base_url = #{baseUrl}, model = #{model}, "
            + "encrypted_api_key = #{encryptedApiKey}, status = 'UNVERIFIED', last_tested_at = NULL, "
            + "updated_at = #{updatedAt} WHERE id = #{id} AND user_id = #{userId}")
    int updateConfig(@Param("id") Long id,
                     @Param("userId") Long userId,
                     @Param("baseUrl") String baseUrl,
                     @Param("model") String model,
                     @Param("encryptedApiKey") String encryptedApiKey,
                     @Param("updatedAt") LocalDateTime updatedAt);

    @Delete("DELETE FROM user_ai_provider WHERE user_id = #{userId} AND provider = #{provider}")
    int deleteByUserAndProvider(@Param("userId") Long userId, @Param("provider") String provider);

    /**
     * 清空本人的默认标记；显式写回原值以保留各条配置自己的最近更新时间。
     */
    @Update("UPDATE user_ai_provider SET is_active = 0, updated_at = updated_at "
            + "WHERE user_id = #{userId} AND is_active = 1")
    int clearActive(@Param("userId") Long userId);

    @Update("UPDATE user_ai_provider SET is_active = 1, updated_at = #{updatedAt} "
            + "WHERE id = #{id} AND user_id = #{userId}")
    int activate(@Param("id") Long id,
                 @Param("userId") Long userId,
                 @Param("updatedAt") LocalDateTime updatedAt);

    @Update("UPDATE user_ai_provider SET status = #{status}, last_tested_at = #{lastTestedAt}, "
            + "updated_at = #{updatedAt} WHERE id = #{id} AND user_id = #{userId}")
    int updateTestResult(@Param("id") Long id,
                         @Param("userId") Long userId,
                         @Param("status") String status,
                         @Param("lastTestedAt") LocalDateTime lastTestedAt,
                         @Param("updatedAt") LocalDateTime updatedAt);
}
