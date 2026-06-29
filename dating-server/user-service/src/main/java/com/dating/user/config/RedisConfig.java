package com.dating.user.config;

import com.dating.user.constant.UserCacheKey;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.data.redis.connection.RedisConnectionFactory;
import org.springframework.data.redis.core.StringRedisTemplate;

@Configuration
public class RedisConfig {

    @Value("${app.cache.key-prefix:ling}")
    private String keyPrefix;

    @Bean
    public StringRedisTemplate stringRedisTemplate(RedisConnectionFactory factory) {
        return new StringRedisTemplate(factory);
    }

    /** 所有 key 通过此 bean 拼前缀，禁止业务层硬编码前缀 */
    @Bean
    public UserCacheKey userCacheKey() {
        return new UserCacheKey(keyPrefix);
    }
}
