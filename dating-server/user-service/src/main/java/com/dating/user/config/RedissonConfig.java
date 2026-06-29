package com.dating.user.config;

import org.redisson.spring.starter.RedissonAutoConfigurationCustomizer;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

/**
 * Redisson 配置（注册解析分布式锁 design §5.3）。
 * 连接复用 Spring Data Redis 配置，仅补充 database 号。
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
