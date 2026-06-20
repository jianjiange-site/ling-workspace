package com.dating.post.config;

import org.redisson.api.RedissonClient;
import org.redisson.spring.starter.RedissonAutoConfigurationCustomizer;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

/**
 * Redisson 配置（分布式锁 + BloomFilter）。
 * 连接复用 Spring Data Redis 的 application-dev.yml 配置，
 * 通过 RedissonAutoConfigurationCustomizer 补充 database 号。
 */
@Configuration
public class RedissonConfig {

    @Value("${spring.data.redis.database:1}")
    private int database;

    @Bean
    public RedissonAutoConfigurationCustomizer redissonCustomizer() {
        return config -> config.useSingleServer().setDatabase(database);
    }

    /** BloomFilter key 前缀由 PostCacheKey.readBloom() 统一管理，此处仅注入 client */
    @Bean
    public RedissonClient redissonClient(RedissonClient client) {
        return client;
    }
}
