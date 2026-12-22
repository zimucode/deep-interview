package com.deepinterview.report.mapper;

import java.time.LocalDateTime;
import java.util.List;
import org.apache.ibatis.annotations.Insert;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;
import org.apache.ibatis.annotations.Select;
import org.apache.ibatis.annotations.Update;

/**
 * 报告相关的 MyBatis Mapper（注解 SQL，风格与 interview 模块一致）。
 *
 * <p>report / report_job 表在 V2 迁移里已建好，本模块只做读写；
 * report_job_step 由 V6 迁移新增，用于把逐题分析与整体汇总拆成可独立重试的步骤。
 * 面试侧的会话、计划项、轮次与评估由 interview 模块的只读接口提供，本 Mapper 不查那些表。
 */
@Mapper
public interface ReportMapper {

    String REPORT_COLUMNS = "id, session_id, user_id, status, summary, technical_json, soft_skill_json, "
            + "per_question_json, improvements_json, completeness_note, model_name, prompt_version, "
            + "error_message, generated_at, created_at, updated_at";

    String JOB_COLUMNS = "id, session_id, status, attempt, max_attempt, next_run_at, locked_at, "
            + "locked_by, last_error, created_at, updated_at";

    String STEP_COLUMNS = "id, session_id, step_key, status, attempt, result_json, error_message, "
            + "created_at, updated_at";

    @Select("SELECT " + REPORT_COLUMNS + " FROM report WHERE session_id = #{sessionId}")
    ReportRecord findReportBySessionId(@Param("sessionId") Long sessionId);

    @Select("SELECT " + REPORT_COLUMNS + " FROM report WHERE session_id = #{sessionId} AND user_id = #{userId}")
    ReportRecord findReportBySessionIdAndUserId(@Param("sessionId") Long sessionId,
                                                 @Param("userId") Long userId);

    @Select("SELECT " + REPORT_COLUMNS + " FROM report WHERE user_id = #{userId} ORDER BY id DESC")
    List<ReportRecord> listReportsByUserId(@Param("userId") Long userId);

    @Insert("INSERT INTO report (session_id, user_id, status, created_at, updated_at) "
            + "VALUES (#{sessionId}, #{userId}, #{status}, #{createdAt}, #{updatedAt})")
    int insertReport(@Param("sessionId") Long sessionId,
                     @Param("userId") Long userId,
                     @Param("status") String status,
                     @Param("createdAt") LocalDateTime createdAt,
                     @Param("updatedAt") LocalDateTime updatedAt);

    @Update("UPDATE report SET status = #{status}, summary = #{summary}, technical_json = #{technicalJson}, "
            + "soft_skill_json = #{softSkillJson}, per_question_json = #{perQuestionJson}, "
            + "improvements_json = #{improvementsJson}, completeness_note = #{completenessNote}, "
            + "model_name = #{modelName}, prompt_version = #{promptVersion}, error_message = #{errorMessage}, "
            + "generated_at = #{generatedAt}, updated_at = #{updatedAt} WHERE session_id = #{sessionId}")
    int updateReportContent(@Param("sessionId") Long sessionId,
                             @Param("status") String status,
                             @Param("summary") String summary,
                             @Param("technicalJson") String technicalJson,
                             @Param("softSkillJson") String softSkillJson,
                             @Param("perQuestionJson") String perQuestionJson,
                             @Param("improvementsJson") String improvementsJson,
                             @Param("completenessNote") String completenessNote,
                             @Param("modelName") String modelName,
                             @Param("promptVersion") String promptVersion,
                             @Param("errorMessage") String errorMessage,
                             @Param("generatedAt") LocalDateTime generatedAt,
                             @Param("updatedAt") LocalDateTime updatedAt);

    @Update("UPDATE report SET status = #{status}, error_message = #{errorMessage}, updated_at = #{updatedAt} "
            + "WHERE session_id = #{sessionId}")
    int updateReportStatus(@Param("sessionId") Long sessionId,
                            @Param("status") String status,
                            @Param("errorMessage") String errorMessage,
                            @Param("updatedAt") LocalDateTime updatedAt);

    /**
     * 生成过程中的进度更新：只改状态与逐题结果，不覆盖其它列。
     */
    @Update("UPDATE report SET status = #{status}, per_question_json = #{perQuestionJson}, "
            + "completeness_note = #{completenessNote}, updated_at = #{updatedAt} WHERE session_id = #{sessionId}")
    int updateReportProgress(@Param("sessionId") Long sessionId,
                              @Param("status") String status,
                              @Param("perQuestionJson") String perQuestionJson,
                              @Param("completenessNote") String completenessNote,
                              @Param("updatedAt") LocalDateTime updatedAt);

    @Select("SELECT " + JOB_COLUMNS + " FROM report_job WHERE session_id = #{sessionId}")
    ReportJobRecord findJobBySessionId(@Param("sessionId") Long sessionId);

    /**
     * 到期待执行的任务（用于重启后的补偿扫描）。
     */
    @Select("SELECT " + JOB_COLUMNS + " FROM report_job WHERE status = 'PENDING' "
            + "AND next_run_at <= #{now} ORDER BY next_run_at ASC LIMIT 20")
    List<ReportJobRecord> findRequeueableJobs(@Param("now") LocalDateTime now);

    /**
     * 把领取后长时间没有进展的任务重置为待执行（进程重启后遗留的 RUNNING）。
     */
    @Update("UPDATE report_job SET status = 'PENDING', locked_at = NULL, locked_by = NULL, "
            + "next_run_at = #{now}, updated_at = #{now} "
            + "WHERE status = 'RUNNING' AND locked_at IS NOT NULL AND locked_at < #{staleBefore}")
    int resetStaleRunningJobs(@Param("staleBefore") LocalDateTime staleBefore,
                              @Param("now") LocalDateTime now);

    @Insert("INSERT INTO report_job (session_id, status, attempt, max_attempt, next_run_at, created_at, updated_at) "
            + "VALUES (#{sessionId}, #{status}, 0, #{maxAttempt}, #{nextRunAt}, #{createdAt}, #{updatedAt})")
    int insertJob(@Param("sessionId") Long sessionId,
                  @Param("status") String status,
                  @Param("maxAttempt") int maxAttempt,
                  @Param("nextRunAt") LocalDateTime nextRunAt,
                  @Param("createdAt") LocalDateTime createdAt,
                  @Param("updatedAt") LocalDateTime updatedAt);

    /**
     * 原子领取任务：只有到期的 PENDING 任务才能被领取，避免多实例重复执行。
     */
    @Update("UPDATE report_job SET status = 'RUNNING', attempt = attempt + 1, locked_at = #{lockedAt}, "
            + "locked_by = #{lockedBy}, updated_at = #{lockedAt} "
            + "WHERE session_id = #{sessionId} AND status = 'PENDING' AND next_run_at <= #{lockedAt}")
    int claimJob(@Param("sessionId") Long sessionId,
                 @Param("lockedAt") LocalDateTime lockedAt,
                 @Param("lockedBy") String lockedBy);

    @Update("UPDATE report_job SET status = #{status}, next_run_at = #{nextRunAt}, last_error = #{lastError}, "
            + "locked_at = NULL, locked_by = NULL, updated_at = #{updatedAt} WHERE session_id = #{sessionId}")
    int updateJob(@Param("sessionId") Long sessionId,
                  @Param("status") String status,
                  @Param("nextRunAt") LocalDateTime nextRunAt,
                  @Param("lastError") String lastError,
                  @Param("updatedAt") LocalDateTime updatedAt);

    @Select("SELECT " + STEP_COLUMNS + " FROM report_job_step WHERE session_id = #{sessionId} "
            + "ORDER BY step_key ASC")
    List<ReportJobStepRecord> findStepsBySessionId(@Param("sessionId") Long sessionId);

    @Select("SELECT " + STEP_COLUMNS + " FROM report_job_step WHERE session_id = #{sessionId} "
            + "AND step_key = #{stepKey}")
    ReportJobStepRecord findStep(@Param("sessionId") Long sessionId, @Param("stepKey") String stepKey);

    @Insert("INSERT INTO report_job_step (session_id, step_key, status, attempt, result_json, error_message, "
            + "created_at, updated_at) VALUES (#{sessionId}, #{stepKey}, #{status}, 1, #{resultJson}, "
            + "#{errorMessage}, #{createdAt}, #{updatedAt})")
    int insertStep(@Param("sessionId") Long sessionId,
                   @Param("stepKey") String stepKey,
                   @Param("status") String status,
                   @Param("resultJson") String resultJson,
                   @Param("errorMessage") String errorMessage,
                   @Param("createdAt") LocalDateTime createdAt,
                   @Param("updatedAt") LocalDateTime updatedAt);

    @Update("UPDATE report_job_step SET status = #{status}, attempt = attempt + 1, result_json = #{resultJson}, "
            + "error_message = #{errorMessage}, updated_at = #{updatedAt} "
            + "WHERE session_id = #{sessionId} AND step_key = #{stepKey}")
    int updateStep(@Param("sessionId") Long sessionId,
                   @Param("stepKey") String stepKey,
                   @Param("status") String status,
                   @Param("resultJson") String resultJson,
                   @Param("errorMessage") String errorMessage,
                   @Param("updatedAt") LocalDateTime updatedAt);
}
