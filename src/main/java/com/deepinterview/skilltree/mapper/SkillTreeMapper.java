package com.deepinterview.skilltree.mapper;

import com.deepinterview.skilltree.domain.SkillTreeRecord;
import java.util.List;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;
import org.apache.ibatis.annotations.Select;

/**
 * 知识树 Mapper。内置树 user_id 为 NULL，对所有登录用户可见；
 * 用户树只对本人可见，归属校验在服务层完成。
 */
@Mapper
public interface SkillTreeMapper {

    String COLUMNS = "id, user_id, direction, level, name, schema_json, source, status, "
            + "version, created_at, updated_at";

    @Select("SELECT " + COLUMNS + " FROM skill_tree "
            + "WHERE user_id IS NULL OR user_id = #{userId} "
            + "ORDER BY source DESC, id ASC")
    List<SkillTreeRecord> findVisibleByUserId(@Param("userId") Long userId);

    @Select("SELECT " + COLUMNS + " FROM skill_tree WHERE id = #{id}")
    SkillTreeRecord findById(@Param("id") Long id);
}
