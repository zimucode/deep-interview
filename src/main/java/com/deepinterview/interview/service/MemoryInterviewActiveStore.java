package com.deepinterview.interview.service;

import com.deepinterview.interview.domain.InterviewState;
import com.deepinterview.interview.mapper.InterviewArchiveMapper;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.atomic.AtomicLong;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.stereotype.Component;

/**
 * 自动化测试用的内存活动态存储。仅在 app.interview.store=memory 时启用。
 */
@Component
@ConditionalOnProperty(name = "app.interview.store", havingValue = "memory")
public class MemoryInterviewActiveStore implements InterviewActiveStore {

    private final Map<Long, InterviewState> sessions = new ConcurrentHashMap<>();
    private final AtomicLong sequence = new AtomicLong(0L);
    private final InterviewArchiveMapper archiveMapper;
    private volatile boolean seeded;

    public MemoryInterviewActiveStore(InterviewArchiveMapper archiveMapper) {
        this.archiveMapper = archiveMapper;
    }

    @Override
    public InterviewState get(Long sessionId) {
        return sessions.get(sessionId);
    }

    @Override
    public void save(InterviewState state) {
        sessions.put(state.sessionId, state);
    }

    @Override
    public void delete(Long sessionId, Long userId) {
        InterviewState state = sessions.get(sessionId);
        if (state != null && (userId == null || userId.equals(state.userId))) {
            sessions.remove(sessionId);
        }
    }

    @Override
    public List<InterviewState> listByUser(Long userId) {
        List<InterviewState> result = new ArrayList<>();
        for (InterviewState state : sessions.values()) {
            if (userId.equals(state.userId)) {
                result.add(state);
            }
        }
        return result;
    }

    @Override
    public long nextSessionId() {
        if (!seeded) {
            synchronized (this) {
                if (!seeded) {
                    sequence.set(archiveMapper.maxSessionId());
                    seeded = true;
                }
            }
        }
        return sequence.incrementAndGet();
    }
}
