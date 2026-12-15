package com.deepinterview;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.cache.CacheManager;
import org.springframework.test.context.ActiveProfiles;

import static org.assertj.core.api.Assertions.assertThat;

@SpringBootTest
@ActiveProfiles("test")
class DeepInterviewApplicationTests {

    @Autowired
    private CacheManager cacheManager;

    @Test
    void contextLoadsAndCacheManagerIsRedis() {
        assertThat(cacheManager).isNotNull();
        assertThat(cacheManager.getClass().getName()).contains("Redis");
    }
}
