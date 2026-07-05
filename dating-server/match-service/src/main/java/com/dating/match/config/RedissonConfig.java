package com.dating.match.config;

import org.redisson.spring.starter.RedissonAutoConfigurationCustomizer;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

/**
 * Redisson 配置（分布式锁）。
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
}
