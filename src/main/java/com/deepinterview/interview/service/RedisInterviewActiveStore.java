package com.deepinterview.interview.service;

import com.deepinterview.interview.domain.InterviewState;
import com.deepinterview.interview.mapper.InterviewArchiveMapper;
import java.time.Duration;
import java.util.ArrayList;
import java.util.List;
import java.util.Set;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.stereotype.Component;
import tools.jackson.databind.ObjectMapper;

/**
 * 生产活动态存储：每个进行中的面试会话是一个 Redis String(JSON) 文档，TTL 24 小时。
 * 归档时删除文档；登录 Session 与这里使用的 key 前缀互不影响。
 */
@Component
@ConditionalOnProperty(name = "app.interview.store", havingValue = "redis", matchIfMissing = true)
public class RedisInterviewActiveStore implements InterviewActiveStore {

    private static final Logger log = LoggerFactory.getLogger(RedisInterviewActiveStore.class);
    private static final String SESSION_PREFIX = "deepinterview:interview:session:";
    private static final String USER_ACTIVE_PREFIX = "deepinterview:interview:user:";
    private static final String SEQ_KEY = "deepinterview:interview:session-seq";
    private static final Duration TTL = Duration.ofHours(24);

    private final StringRedisTemplate redis;
    private final ObjectMapper objectMapper;
    private final InterviewArchiveMapper archiveMapper;

    public RedisInterviewActiveStore(StringRedisTemplate redis, ObjectMapper objectMapper,
                                     InterviewArchiveMapper archiveMapper) {
        this.redis = redis;
        this.objectMapper = objectMapper;
        this.archiveMapper = archiveMapper;
    }

    @Override
    public InterviewState get(Long sessionId) {
        String json = redis.opsForValue().get(SESSION_PREFIX + sessionId);
        if (json == null) {
            return null;
        }
        try {
            return objectMapper.readValue(json, InterviewState.class);
        } catch (RuntimeException e) {
            log.warn("读取面试活动态失败 sessionId={}: {}", sessionId, e.getMessage());
            return null;
        }
    }

    @Override
    public void save(InterviewState state) {
        try {
            redis.opsForValue().set(SESSION_PREFIX + state.sessionId,
                    objectMapper.writeValueAsString(state), TTL);
            String userKey = USER_ACTIVE_PREFIX + state.userId + ":active";
            redis.opsForSet().add(userKey, String.valueOf(state.sessionId));
            redis.expire(userKey, TTL);
        } catch (RuntimeException e) {
            throw new IllegalStateException("保存面试活动态失败：" + e.getMessage(), e);
        }
    }

    @Override
    public void delete(Long sessionId, Long userId) {
        redis.delete(SESSION_PREFIX + sessionId);
        if (userId != null) {
            redis.opsForSet().remove(USER_ACTIVE_PREFIX + userId + ":active", String.valueOf(sessionId));
        }
    }

    @Override
    public List<InterviewState> listByUser(Long userId) {
        String userKey = USER_ACTIVE_PREFIX + userId + ":active";
        Set<String> ids = redis.opsForSet().members(userKey);
        List<InterviewState> result = new ArrayList<>();
        if (ids == null) {
            return result;
        }
        for (String rawId : ids) {
            try {
                InterviewState state = get(Long.valueOf(rawId));
                if (state == null) {
                    redis.opsForSet().remove(userKey, rawId);
                } else if (userId.equals(state.userId)) {
                    result.add(state);
                }
            } catch (NumberFormatException ignored) {
                redis.opsForSet().remove(userKey, rawId);
            }
        }
        return result;
    }

    @Override
    public long nextSessionId() {
        String current = redis.opsForValue().get(SEQ_KEY);
        if (current == null) {
            long max = archiveMapper.maxSessionId();
            redis.opsForValue().setIfAbsent(SEQ_KEY, String.valueOf(max));
        }
        Long id = redis.opsForValue().increment(SEQ_KEY);
        if (id == null) {
            throw new IllegalStateException("无法分配面试会话 id");
        }
        return id;
    }
}
