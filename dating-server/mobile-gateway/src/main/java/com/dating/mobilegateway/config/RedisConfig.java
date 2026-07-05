package com.dating.mobilegateway.config;

import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.data.redis.connection.RedisConnectionFactory;
import org.springframework.data.redis.core.StringRedisTemplate;

/**
 * Redis：JWT 黑名单 / refresh 索引 / 短信验证码 / 限流计数（前缀 gateway:，必带 TTL）。
 * 全部是字符串/数值语义，统一用 StringRedisTemplate，避免 JDK 序列化脏 key。
 */
@Configuration
public class RedisConfig {

    @Bean
    public StringRedisTemplate stringRedisTemplate(RedisConnectionFactory cf) {
        return new StringRedisTemplate(cf);
    }
}
