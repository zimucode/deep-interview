package com.deepinterview.review.service;

import com.deepinterview.review.mapper.KnowledgeAssessmentMapper;
import com.deepinterview.review.mapper.KnowledgeAssessmentRecord;
import com.deepinterview.review.mapper.UserKnowledgeMasteryMapper;
import com.deepinterview.review.mapper.UserKnowledgeMasteryRecord;
import java.time.LocalDateTime;
import java.util.Collection;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;
import org.springframework.stereotype.Service;

/**
 * 掌握度重算：完全由证据行推导，幂等，删除面试后重算即自动回退。
 *
 * <p>等级口径（已确认决策）：
 * <ul>
 *   <li>单场最多推「初步掌握 PRELIMINARY」；「已掌握 MASTERED」需 ≥2 场独立正向证据；</li>
 *   <li>最近一场 FAIL 降一级，但不会把「已掌握」直接打回「薄弱」；</li>
 *   <li>session_count 数独立场数，evidence_count 数有效证据题数；</li>
 *   <li>未作答/跳过/提示（UNASSESSED）不计入任何统计。</li>
 * </ul>
 */
@Service
public class MasteryService {

    public static final String UNKNOWN = "UNKNOWN";
    public static final String WEAK = "WEAK";
    public static final String NEEDS_PRACTICE = "NEEDS_PRACTICE";
    public static final String PRELIMINARY = "PRELIMINARY";
    public static final String MASTERED = "MASTERED";

    private final KnowledgeAssessmentMapper assessmentMapper;
    private final UserKnowledgeMasteryMapper masteryMapper;

    public MasteryService(KnowledgeAssessmentMapper assessmentMapper,
                          UserKnowledgeMasteryMapper masteryMapper) {
        this.assessmentMapper = assessmentMapper;
        this.masteryMapper = masteryMapper;
    }

    /**
     * 重算指定节点的掌握度（证据已被删除的节点会回落到 UNKNOWN）。
     */
    public void recompute(Long userId, Collection<Long> nodeIds) {
        for (Long nodeId : nodeIds) {
            recomputeOne(userId, nodeId);
        }
    }

    private void recomputeOne(Long userId, Long nodeId) {
        List<KnowledgeAssessmentRecord> rows =
                assessmentMapper.findAssessedByUserAndNode(userId, nodeId);
        String level;
        int evidenceCount = rows.size();
        int sessionCount;
        Long lastSessionId = null;
        LocalDateTime lastAssessedAt = null;
        if (rows.isEmpty()) {
            level = UNKNOWN;
            sessionCount = 0;
        } else {
            Set<Long> sessions = new LinkedHashSet<>();
            Set<Long> positiveSessions = new LinkedHashSet<>();
            boolean anyPartial = false;
            for (KnowledgeAssessmentRecord row : rows) {
                sessions.add(row.sessionId());
                if ("STRONG_PASS".equals(row.outcome()) || "PASS".equals(row.outcome())) {
                    positiveSessions.add(row.sessionId());
                }
                if ("PARTIAL".equals(row.outcome())) {
                    anyPartial = true;
                }
            }
            sessionCount = sessions.size();
            if (positiveSessions.size() >= 2) {
                level = MASTERED;
            } else if (positiveSessions.size() == 1) {
                level = PRELIMINARY;
            } else if (anyPartial) {
                level = NEEDS_PRACTICE;
            } else {
                level = WEAK;
            }
            KnowledgeAssessmentRecord last = rows.get(rows.size() - 1);
            if ("FAIL".equals(last.outcome())) {
                level = downgrade(level);
            }
            lastSessionId = last.sessionId();
            lastAssessedAt = last.createdAt();
        }

        LocalDateTime now = LocalDateTime.now();
        UserKnowledgeMasteryRecord existing = masteryMapper.findByUserAndNode(userId, nodeId);
        UserKnowledgeMasteryRecord record = new UserKnowledgeMasteryRecord(
                existing == null ? null : existing.id(), userId, nodeId, level,
                evidenceCount, sessionCount, lastSessionId, lastAssessedAt, now);
        if (existing == null) {
            masteryMapper.insert(record);
        } else {
            masteryMapper.updateByUserAndNode(record);
        }
    }

    /** FAIL 降一级：MASTERED→PRELIMINARY→NEEDS_PRACTICE→WEAK，WEAK 不再降。 */
    private String downgrade(String level) {
        return switch (level) {
            case MASTERED -> PRELIMINARY;
            case PRELIMINARY -> NEEDS_PRACTICE;
            case NEEDS_PRACTICE -> WEAK;
            default -> level;
        };
    }
}