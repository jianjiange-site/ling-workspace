package com.dating.match;

import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.scheduling.annotation.EnableAsync;
import org.springframework.scheduling.annotation.EnableScheduling;

/**
 * match-service：卡片队列 / 划卡配额 / 匹配触发 / Like·Visit。
 * 纯 gRPC 服务，HTTP 端口仅承载 Actuator。
 */
@EnableAsync
@EnableScheduling
@SpringBootApplication
public class MatchApplication {

    public static void main(String[] args) {
        SpringApplication.run(MatchApplication.class, args);
    }
}
