package com.deepinterview.resume.mapper;

import com.deepinterview.resume.domain.Resume;
import com.deepinterview.resume.domain.ResumeStatus;
import java.util.List;
import org.apache.ibatis.annotations.Delete;
import org.apache.ibatis.annotations.Insert;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;
import org.apache.ibatis.annotations.Select;
import org.apache.ibatis.annotations.Update;

@Mapper
public interface ResumeMapper {

    String COLUMNS = "id, user_id, name, status, source_type, file_id, raw_text, draft_json, "
            + "confirmed_json, sections_json, parent_id, confirmed_at, parse_error, created_at, updated_at";

    @Select("SELECT " + COLUMNS + " FROM resume WHERE id = #{id} AND user_id = #{userId}")
    Resume findByIdAndUserId(@Param("id") Long id, @Param("userId") Long userId);

    @Select("SELECT " + COLUMNS + " FROM resume WHERE user_id = #{userId} ORDER BY updated_at DESC, id DESC")
    List<Resume> findAllByUserId(Long userId);

    @Select("SELECT COUNT(*) FROM resume WHERE user_id = #{userId} AND status = 'READY'")
    int countReadyByUserId(Long userId);

    @Select("SELECT COUNT(*) FROM resume WHERE user_id = #{userId}")
    int countByUserId(Long userId);

    /**
     * 简历数量上限的并发保护：先锁住用户行，同一用户的新建操作串行执行。
     */
    @Select("SELECT id FROM app_user WHERE id = #{userId} FOR UPDATE")
    Long lockUserForResumeCreation(@Param("userId") Long userId);

    /**
     * 锁定并返回该用户的全部简历 id。使用锁定读，保证能看到并发事务刚提交的简历。
     */
    @Select("SELECT id FROM resume WHERE user_id = #{userId} FOR UPDATE")
    List<Long> lockResumeIdsByUserId(@Param("userId") Long userId);

    /**
     * 读取当前连接上最近一次自增主键。必须与 INSERT 在同一事务（同一连接）内调用。
     * 用于解决 record 不可变、MyBatis 无法回填主键的问题。
     */
    @Select("SELECT LAST_INSERT_ID()")
    Long lastInsertId();

    @Insert("INSERT INTO resume (user_id, name, status, source_type, file_id, raw_text, draft_json, "
            + "confirmed_json, sections_json, parent_id, confirmed_at, parse_error) "
            + "VALUES (#{userId}, #{name}, #{status}, #{sourceType}, #{fileId}, #{rawText}, #{draftJson}, "
            + "#{confirmedJson}, #{sectionsJson}, #{parentId}, #{confirmedAt}, #{parseError})")
    int insert(Resume resume);

    @Update("UPDATE resume SET name = #{name}, draft_json = #{draftJson}, confirmed_json = #{confirmedJson}, "
            + "confirmed_at = #{confirmedAt}, status = #{status}, parse_error = #{parseError}, "
            + "updated_at = CURRENT_TIMESTAMP(3) WHERE id = #{id} AND user_id = #{userId}")
    int updateContent(Resume resume);

    @Update("UPDATE resume SET confirmed_json = #{confirmedJson}, status = #{status}, "
            + "confirmed_at = #{confirmedAt}, parse_error = #{parseError}, "
            + "updated_at = CURRENT_TIMESTAMP(3) WHERE id = #{id} AND user_id = #{userId}")
    int confirm(Resume resume);

    @Update("UPDATE resume SET draft_json = #{draftJson}, status = #{status}, parse_error = #{parseError}, "
            + "updated_at = CURRENT_TIMESTAMP(3) "
            + "WHERE id = #{id} AND user_id = #{userId}")
    int updateParseResult(@Param("id") Long id, @Param("userId") Long userId,
                          @Param("draftJson") String draftJson,
                          @Param("status") ResumeStatus status,
                          @Param("parseError") String parseError);

    @Delete("DELETE FROM resume WHERE id = #{id} AND user_id = #{userId}")
    int deleteByIdAndUserId(@Param("id") Long id, @Param("userId") Long userId);
}
